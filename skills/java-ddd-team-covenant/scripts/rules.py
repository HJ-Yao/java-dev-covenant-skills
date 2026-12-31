"""Offline rule planner. Python 3.9+, standard library only."""
import argparse
import hashlib
import json
import os
import re
import sys
import tempfile
import uuid
from dataclasses import dataclass, asdict
from pathlib import Path

PHASES = ("analyze", "model", "design", "code", "test", "deploy")
STATUSES = ("PENDING", "PASSED", "FAILED", "UNVERIFIED", "NOT_APPLICABLE")
WORD = re.compile(r"[a-zA-Z0-9][a-zA-Z0-9._-]*\Z")
HEADER = re.compile(r"^ {0,3}(#{1,6})\s+(.+)$")
FENCE = re.compile(r"^ {0,3}(\x60{3,}|~{3,})(.*)$")
META = re.compile(r"<!-- rule (.+?) -->")


def require(ok, message):
    if not ok:
        raise ValueError(message)


def digest(data):
    if not isinstance(data, bytes):
        data = str(data).encode("utf-8")
    return hashlib.sha256(data).hexdigest()


def csv(value):
    parts = value.split(",") if value else []
    require(all(WORD.fullmatch(x) for x in parts), "Invalid identifier: " + value)
    return parts


def properties(path):
    """Read the UTF-8 key=value subset used by this repository."""
    result = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith(("#", "!")):
            continue
        key, sep, value = line.partition("=")
        require(sep, "Invalid property: " + line)
        result[key.strip()] = value.strip().replace("\\\\", "\\")
    return result


@dataclass
class Rule:
    id: str
    phase: str
    when: str
    needs: list
    check: str
    owner: str
    source: str
    body: str


class Planner:
    def __init__(self, base):
        self.routes = properties(base / "scripts/routes.properties")
        self.base = base
        self.catalog, self.plan, self.state = {}, {}, {}
        self.facts, self.vocabulary, self.missing = set(), set(), set()
        self.active, self.installed = {}, {}

    def matches(self, expression):
        if expression == "*":
            return True
        hit = False
        for branch in expression.split(","):
            terms = branch.split("+")
            require(all(WORD.fullmatch(x) for x in terms), "Invalid fact: " + expression)
            self.vocabulary.update(terms)
            hit |= all(x in self.facts for x in terms)
        return hit

    def parse(self, path, owner):
        fence = meta = None
        parent = heading = ""
        enabled = False
        body = []
        start = 0

        def add():
            text = "\n".join(body).strip()
            if not text and meta is None:
                return
            source = f"{path.name}:{start}"
            require(meta is not None and text, "Missing rule or body: " + source)
            require(all(meta.get(k) for k in ("id", "phase", "on")), "Missing metadata: " + source)
            rid, phase, when = (meta[k] for k in ("id", "phase", "on"))
            require(WORD.fullmatch(rid) and phase in PHASES, "Invalid rule: " + source)
            self.matches(when)
            needs, check = csv(meta.get("needs", "")), meta.get("check", "")
            csv(check)
            title = (parent + "\n" if heading.startswith("### ") else "") + heading
            require(rid not in self.catalog, "Duplicate id: " + rid)
            self.catalog[rid] = Rule(rid, phase, when, needs, check, owner, source, title + "\n" + text + "\n")

        for n, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
            f, h = FENCE.match(line), HEADER.match(line)
            if fence:
                if f and f.group(1).startswith(fence) and not f.group(2).strip():
                    fence = None
            elif f:
                fence = f.group(1)
            elif h and len(h.group(1)) <= 3:
                if enabled:
                    add()
                if len(h.group(1)) <= 2:
                    parent = line
                    enabled = len(h.group(1)) == 2 and h.group(2).strip() not in {"目录", "参考", "工具与来源"}
                heading, start, meta, body = line, n, None, []
                continue
            elif line.startswith("<!-- rule"):
                tag = META.fullmatch(line)
                require(enabled and tag and meta is None and not any(x.strip() for x in body),
                        f"Misplaced rule {path}:{n}")
                meta = {}
                for pair in tag.group(1).split():
                    key, sep, value = pair.partition("=")
                    require(sep and value and key in {"id", "phase", "on", "check", "needs"} and key not in meta,
                            "Invalid metadata: " + pair)
                    meta[key] = value
                continue
            if enabled:
                body.append(line)
        require(fence is None, "Unclosed fence in " + str(path))
        if enabled:
            add()

    def load(self, folder, chain=None):
        chain = set() if chain is None else chain
        name = folder.name
        require(name not in chain, "Skill cycle: " + name)
        if name in self.active:
            return
        chain.add(name)
        self.active[name] = str(folder)
        entry = (folder / "SKILL.md").read_text(encoding="utf-8")
        require(any(l.strip() == "name: " + name for l in entry.splitlines()), "Unexpected skill: " + name)
        for path in sorted((folder / "references").glob("*.md")):
            self.parse(path, name)
        for child in re.findall(r"^\| \x60([a-z][a-z0-9-]+)\x60 \| ", entry, re.M):
            condition = self.routes.get("route." + child)
            require(condition is not None, "Missing routing policy: " + child)
            if self.matches(condition):
                path = self.installed.get(child, folder.parent / child)
                if (path / "SKILL.md").is_file():
                    self.load(path.resolve(), chain)
                else:
                    self.missing.add(child)
        chain.remove(name)

    def include(self, rid, output, stack=None):
        stack = set() if stack is None else stack
        if rid in output:
            return
        require(rid in self.catalog, "Missing dependency " + rid)
        require(rid not in stack, "Rule cycle: " + rid)
        stack.add(rid)
        rule = self.catalog[rid]
        for dep in rule.needs:
            self.include(dep, output, stack)
            parent = self.catalog[dep]
            require(PHASES.index(parent.phase) <= PHASES.index(rule.phase), "Late prerequisite for " + rid)
            require(parent.owner == rule.owner, "Rule dependency crosses skill boundary: " + rid)
        stack.remove(rid)
        output[rid] = rule

    def build(self):
        self.load(self.base)
        checked = {}
        for rule in self.catalog.values():
            self.include(rule.id, checked)
        require(checked, "No rules found")
        for phase in PHASES:
            for rule in self.catalog.values():
                if rule.phase == phase and self.matches(rule.when):
                    self.include(rule.id, self.plan)

    def inventory(self, root):
        paths, candidates, extensions = {}, {}, {}
        skip = {".git", ".gradle", ".idea", ".agents", ".claude", "out", "build", "target", "node_modules"}
        allowed = {"java", "kt", "xml", "gradle", "kts", "properties", "yml", "yaml",
                   "sql", "json", "md", "conf", "sh", "toml", "proto"}
        signals = [(key[7:], term) for key, value in self.routes.items() if key.startswith("signal.")
                   for term in value.split(",")]
        for folder, dirs, files in os.walk(root, followlinks=False):
            folder = Path(folder)
            relative = folder.relative_to(root).as_posix()
            source = bool(re.search(r"(^|/)src/(main|test)(/|$)", relative))
            dirs[:] = sorted(d for d in dirs if not (folder / d).is_symlink() and
                             (source or d not in skip and not (folder / d / "SKILL.md").is_file()))
            for name in sorted(files):
                path = folder / name
                if path.is_symlink():
                    continue
                ext = name.rsplit(".", 1)[-1].lower()
                if ext not in allowed and not name.startswith("Dockerfile"):
                    continue
                rel = path.relative_to(root).as_posix()
                data = path.read_bytes()
                paths[rel] = digest(data)
                extensions[ext] = extensions.get(ext, 0) + 1
                if ext != "md":
                    text = data.decode("utf-8", errors="replace")
                    for fact, term in signals:
                        if fact in self.vocabulary and fact not in self.facts and (term in rel or term in text):
                            candidates.setdefault(fact, rel)
        old = self.state.get("files", {})
        changes = sorted(k for k in paths.keys() | old.keys() if paths.get(k) != old.get(k))
        stale = self.state.get("projectHash") != digest(json.dumps(paths, sort_keys=True))
        return paths, candidates, extensions, changes, stale

    def version(self, rule):
        return digest(json.dumps(asdict(rule), sort_keys=True, ensure_ascii=False))

    def read(self, rule):
        return self.state.get("read", {}).get(rule.id) == self.version(rule)

    def report(self, details=False):
        counts = dict.fromkeys(STATUSES, 0)
        unread = 0
        for phase in PHASES:
            group = [r for r in self.plan.values() if r.phase == phase]
            if not group:
                continue
            remaining = []
            for rule in group:
                result = self.state.get("results", {}).get(rule.id, {})
                status = result.get("status", "PENDING")
                counts[status] += 1
                unread += not self.read(rule)
                if status == "PENDING" or not self.read(rule):
                    remaining.append(rule.id)
                if details or status not in ("PENDING", "PASSED"):
                    print(rule.id, status, result.get("evidence", ""))
            print(phase, len(group), ("remaining=" + ",".join(remaining)) if remaining else "")
        print(f"skills={list(self.active)} rules={len(self.plan)} unread={unread}", counts)
        if self.missing:
            print("MISSING", sorted(self.missing))
        return 0 if self.plan and not self.missing and not unread and (
            counts["PASSED"] + counts["NOT_APPLICABLE"] == len(self.plan)) else 1

    def acknowledge(self, token):
        if token is None:
            return
        require(self.state.get("signature") == self.signature, "Plan changed. Re-plan without --ack")
        require(self.state.get("receipt") == token, "Invalid or stale page receipt")
        for rid in self.state.get("sent", []):
            self.state.setdefault("read", {})[rid] = self.version(self.plan[rid])
        self.state.pop("receipt", None)
        self.state.pop("sent", None)

    def emit(self, args):
        require(not args.phase or args.phase in PHASES, "Unknown phase")
        replay = set(csv(args.again))
        require(replay <= self.plan.keys(), "Replay must be in plan")
        pending = [r for r in self.plan.values() if (r.id in replay if replay else not self.read(r))]
        if not pending:
            print("END all pages acknowledged")
            return
        phase = args.phase or pending[0].phase
        require(PHASES.index(phase) <= PHASES.index(pending[0].phase), "Read earlier phase")
        require(args.limit > 0, "Expected positive budget")
        sent, sections, length = [], [], 0
        for rule in pending:
            if rule.phase != phase:
                break
            section = f"[{rule.id} {rule.source}]\n{rule.body}"
            if length + len(section) > args.limit and sent:
                break
            sent.append(rule.id)
            sections.append(section)
            length += len(section)
        if not sent:
            print("END", phase)
            return
        token = uuid.uuid4().hex[:12]
        self.state.update(receipt=token, sent=sent)
        next_phase = "resume" if replay else pending[len(sent)].phase if len(sent) < len(pending) else "record"
        print("".join(sections), end="")
        print(f"END {phase} --ack {token} NEXT {next_phase}")

    def record(self, ids, status, via, evidence, replace):
        require(status in STATUSES and status != "PENDING" and evidence.strip(), "Evidence and a decision required")
        selected = set()
        for term in ids.split(","):
            if term.startswith("@"):
                group = [r.id for r in self.plan.values() if r.phase == term[1:]]
                require(group, "Unknown group " + term)
                selected.update(group)
            else:
                selected.add(term)
        methods = set(csv(via))
        for rid in selected:
            require(rid in self.plan, "Unplanned rule " + rid)
            rule = self.plan[rid]
            if status in ("PASSED", "NOT_APPLICABLE"):
                require(self.read(rule), "Unacknowledged " + rid)
            if status == "PASSED":
                require({"semantic", *csv(rule.check)} <= methods, rid + " needs semantic," + rule.check)
                require(len(evidence.strip()) >= 3, "Supply a source or verification reference")
                require(replace or rid not in self.state.get("results", {}), "Already assessed " + rid)
        for rid in selected:
            self.state.setdefault("results", {})[rid] = dict(status=status, via=sorted(methods), evidence=evidence)
        print(status, len(selected))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("action", nargs="?")
    parser.add_argument("--session")
    parser.add_argument("--facts", default="")
    parser.add_argument("--project")
    parser.add_argument("--with", dest="with_paths")
    parser.add_argument("--details", action="store_true")
    parser.add_argument("--ack")
    parser.add_argument("--phase", default="")
    parser.add_argument("--limit", type=int, default=4800)
    parser.add_argument("--again", default="")
    parser.add_argument("--ids")
    parser.add_argument("--status")
    parser.add_argument("--via", default="semantic")
    parser.add_argument("--evidence")
    parser.add_argument("--replace", action="store_true")
    parser.add_argument("--batch")
    argv = sys.argv[1:]
    args = parser.parse_args([] if argv in (["--check"], ["--list"]) else argv)
    if argv in (["--check"], ["--list"]):
        args.action = argv[0]
    allowed = {"plan": {"session", "facts", "project", "with_paths", "details", "ack"},
               "read": {"session", "ack", "phase", "limit", "again"},
               "record": {"session", "ids", "status", "via", "evidence", "replace", "batch", "ack"},
               "report": {"session", "ack", "details"}, "--check": set(), "--list": set()}
    require(args.action in allowed, "plan | read | record | report | --check | --list")
    defaults = vars(parser.parse_args([]))
    for key, value in vars(args).items():
        if key != "action" and value != defaults[key]:
            require(key in allowed[args.action], "Unexpected option " + key)
    planner = Planner(Path(__file__).resolve().parent.parent)
    session = None
    if not args.action.startswith("--"):
        if args.action == "plan" and not args.session:
            session = Path(tempfile.mkdtemp(prefix="java-rules-")).resolve()
            planner.state = {"entry": str(planner.base), "root": str(Path(args.project or ".").resolve())}
        else:
            require(args.session, "Missing --session")
            session = Path(args.session).resolve()
            require(session.name.startswith("java-rules-"), "Invalid session")
            planner.state = json.loads((session / "session.json").read_text(encoding="utf-8"))
            require(planner.state["entry"] == str(planner.base), "Use original entry")
        root = Path(planner.state["root"])
        require(root.is_dir(), "Invalid project")
        require(not args.project or root == Path(args.project).resolve(), "Project mismatch")
        planner.facts.update(csv(planner.state.get("facts", "")))
        planner.facts.update(csv(args.facts))
        roots = args.with_paths if args.with_paths is not None else planner.state.get("with", "")
        for path in filter(None, roots.split(os.pathsep)):
            folder = Path(path).resolve()
            planner.installed[folder.name] = folder
        planner.state["with"] = roots
        planner.state["facts"] = ",".join(sorted(planner.facts))
    planner.build()
    if args.action.startswith("--"):
        if args.action == "--list":
            for rule in planner.catalog.values():
                print(rule.id, rule.phase, rule.when, rule.source)
        print(f"OK rules={len(planner.catalog)} facts={len(planner.vocabulary)}")
        return 0
    unknown = planner.facts - planner.vocabulary
    require(not unknown or planner.missing, "Unknown facts " + ",".join(sorted(unknown)))
    planner.signature = digest(json.dumps([sorted(planner.facts), planner.active, sorted(planner.missing),
                                          [asdict(r) for r in planner.plan.values()], planner.routes], sort_keys=True))
    changed = planner.state.get("signature") != planner.signature
    require(not changed or args.action == "plan", "Scope or rule changed. Re-run plan with --session")
    planner.acknowledge(args.ack)
    if changed:
        planner.state.pop("receipt", None)
        planner.state.pop("sent", None)
    if args.action != "read":
        paths, candidates, extensions, changes, stale = planner.inventory(root)
        if args.action == "plan" or stale:
            print("Inventory", extensions, "candidates=" + ",".join(sorted(candidates)))
            if args.details:
                for fact, path in sorted(candidates.items()):
                    print(fact, path)
            if planner.state.get("projectHash") and stale:
                print("Changed=" + str(len(changes)))
                for name in changes if args.details else changes[:8]:
                    print("+/~" if name in paths else "-", name)
        require(not stale or args.action == "plan", "Project changed. Run plan --session again with new facts")
        if changed or stale:
            planner.state.pop("results", None)
        if args.action == "plan":
            planner.state["files"] = paths
            planner.state["projectHash"] = digest(json.dumps(paths, sort_keys=True))
    planner.state["signature"] = planner.signature
    result = 0
    if args.action == "plan":
        print("SESSION", session)
        planner.report()
    elif args.action == "read":
        planner.emit(args)
    elif args.action == "record":
        if args.batch:
            require(not any((args.ids, args.status, args.evidence)) and args.via == "semantic", "Invalid batch options")
            lines = Path(args.batch).read_text(encoding="utf-8-sig").splitlines()
            require(lines, "Empty batch")
            for line in lines:
                parts = line.split(None, 3)
                require(len(parts) == 4, "Expected: ids status via evidence")
                planner.record(*parts, args.replace)
        else:
            require(args.ids and args.status and args.evidence, "Missing record fields")
            planner.record(args.ids, args.status, args.via, args.evidence, args.replace)
    else:
        result = planner.report(args.details)
    pending = session / ("pending-" + uuid.uuid4().hex + ".tmp")
    try:
        pending.write_text(json.dumps(planner.state, ensure_ascii=False, sort_keys=True), encoding="utf-8")
        pending.replace(session / "session.json")
    finally:
        pending.unlink(missing_ok=True)
    return 1 if planner.missing else result


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    try:
        sys.exit(main())
    except (OSError, ValueError, KeyError, TypeError) as error:
        print("Rules:", error, file=sys.stderr)
        sys.exit(2)
