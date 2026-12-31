"""Check Java declarations and Javadoc using the standard library."""
import argparse
import datetime
import os
import re
import sys
from pathlib import Path
from java_source import Source, line, split_params, param_name, closing, IDENT
from rules import properties


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("root", nargs="?")
    parser.add_argument("--limit", type=int, default=20)
    parser.add_argument("--offset", type=int, default=0)
    args = parser.parse_args()
    if not args.root or args.limit < 1 or args.offset < 0:
        parser.error("A source path and valid pagination are required")
    rules = properties(Path(__file__).with_name("java-checks.properties"))
    root = Path(args.root).resolve(strict=True)
    ignored = set(rules["ignore.directories"].split(","))
    files = []
    if root.is_file():
        files = [root] if root.suffix == ".java" else []
    else:
        for directory, dirs, names in os.walk(root, followlinks=False):
            here = Path(directory)
            dirs[:] = sorted(d for d in dirs if d not in ignored and not (here / d).is_symlink()
                             and not ((here / d / "SKILL.md").is_file()))
            files.extend(here / n for n in sorted(names) if n.endswith(".java") and not (here / n).is_symlink())
    if not files:
        raise ValueError("No Java sources")
    findings = []

    def issue(review, rule, path, pos, reason):
        findings.append(("REVIEW" if review else "VIOLATION", rule, f"{path}:{pos}", reason))

    for file in sorted(files):
        text = file.read_text(encoding="utf-8-sig")
        src = Source(text)
        path = file.name if root.is_file() else file.relative_to(root).as_posix()
        for problem in src.problems:
            issue(True, "CODE-004", path, 1, problem + "; verify with project compiler")
        for prefix in (rules["source.roots"], rules["test.roots"]):
            marker = "/" + prefix + "/"
            normalized = "/" + file.as_posix()
            if marker in normalized:
                suffix = normalized.rsplit(marker, 1)[1].rsplit("/", 1)[0] if "/" in normalized.rsplit(marker, 1)[1] else ""
                if suffix != src.package.replace(".", "/"):
                    issue(False, "CODE-004", path, 1, "Package does not match source path")
                break

        def document(pos, name, kind, params=(), returns=False, throws=()):
            doc = src.doc(pos)
            ln = line(text, pos)
            if not doc:
                issue(False, "COM-005" if kind == "enum-value" else "COM-001", path, ln, "Missing Javadoc: " + name)
                if kind in ("type", "record"):
                    issue(False, "COM-003", path, ln, "Missing @author: " + name)
                    issue(False, "COM-003", path, ln, "Require one valid @date: " + name)
                return
            body = re.sub(r"(?m)^\s*\* ?", "", doc[3:-2]).strip()
            if not body or body.startswith("@"):
                issue(False, "COM-001", path, ln, "Missing Javadoc summary: " + name)
            if kind == "type":
                if not re.search(r"@author\s+\S+", body):
                    issue(False, "COM-003", path, ln, "Missing @author: " + name)
                dates = re.findall(r"@date\s+([^\s*]+)", body)
                try:
                    valid = len(dates) == 1 and datetime.datetime.strptime(dates[0], "%Y/%m/%d").strftime("%Y/%m/%d") == dates[0]
                except ValueError:
                    valid = False
                if not valid:
                    issue(False, "COM-003", path, ln, "Require one valid @date: " + name)
            if kind not in ("method", "record", "type"):
                return
            if "{@inheritDoc}" in body:
                issue(True, "COM-012", path, ln, "Check inherited contract: " + name)
                return
            tags = re.findall(r"@param\s+(<\w+>|\w+)([^\n]*)", body)
            expected = set(params)
            for key, desc in tags:
                if key not in expected or not desc.strip() or "@param " in desc:
                    issue(False, "COM-001", path, ln, "Invalid @param: " + key)
                expected.discard(key)
            if expected:
                issue(False, "COM-001", path, ln, "Missing @param for " + ", ".join(sorted(expected)))
            if kind in ("record", "type"):
                return
            ret = re.findall(r"@return\b([^\n]*)", body)
            if len(ret) != int(returns) or any(not x.strip() for x in ret):
                issue(False, "COM-001", path, ln, "Inconsistent @return: " + name)
            declared = re.findall(r"@(?:throws|exception)\s+([\w.]+)([^\n]*)", body)
            for exception in throws:
                if not any(t.split(".")[-1] == exception.split(".")[-1] and desc.strip() for t, desc in declared):
                    issue(False, "COM-001", path, ln, "Missing @throws " + exception + ": " + name)

        def layout(opening, stop, name):
            raw = text[opening + 1:stop]
            parts = split_params(raw)
            if not parts:
                return
            start_line = text.rfind("\n", 0, opening) + 1
            prefix = text[start_line:opening]
            base = len(prefix) - len(prefix.lstrip(" "))
            end_line = text.find("\n", stop)
            if end_line < 0:
                end_line = len(text)
            # Count the declaration only, excluding the method body.
            delimiter = src.code.find("{", stop, end_line)
            if delimiter < 0:
                delimiter = src.code.find(";", stop, end_line)
            width = int(rules["line.width"])
            long = line(text, opening) == line(text, stop) and (delimiter if delimiter >= 0 else stop + 1) - start_line > width
            if len(parts) < int(rules["parameters.vertical"]) and not long:
                return
            cursor = opening + 1
            previous = line(text, opening)
            for part in parts:
                pos = text.find(part, cursor, stop)
                if pos < 0:
                    issue(True, "CODE-004", path, previous, "Review parameter boundaries: " + name)
                    return
                ln = line(text, pos)
                row_start = text.rfind("\n", 0, pos) + 1
                if ln <= previous or text[row_start:pos] != " " * (base + int(rules["indent.spaces"])):
                    issue(False, "CODE-004", path, ln, "Indent each parameter separately: " + name)
                    return
                previous = line(text, pos + len(part) - 1)
                cursor = pos + len(part)
            closing_line = line(text, stop)
            closing_start = text.rfind("\n", 0, stop) + 1
            if closing_line <= previous or text[closing_start:stop] != " " * base:
                issue(False, "CODE-004", path, closing_line, "Align closing parenthesis: " + name)

        for typ in src.types:
            name = typ.name
            if typ.kind == "interface" and text[typ.start - 1:typ.start] != "@" and not name.startswith(rules["interface.prefix"]):
                issue(False, "CODE-004", path, line(text, typ.start), "Interface prefix: " + name)
            # Include annotations and modifiers when locating the preceding doc comment.
            start = typ.start - 1 if typ.start and text[typ.start - 1] == "@" else typ.start
            prefix = re.search(r"(?:(?:public|private|protected|static|final|abstract|sealed|non-sealed|strictfp)\s+)+$",
                               src.code[:start])
            if prefix:
                start = prefix.start()
            generic = re.match(r"(?:class|interface|record)\s+" + re.escape(name) + r"\s*<([^>]+)>", typ.header)
            type_params = ["<" + re.split(r"\s+", p.strip())[0] + ">" for p in split_params(generic.group(1))] if generic else []
            if typ.kind == "anonymous":
                pass
            elif typ.kind == "record":
                opening = src.code.find("(", typ.start, typ.body)
                stop = closing(src.code, opening, "(", ")") if opening >= 0 else -1
                if stop >= 0:
                    components = split_params(text[opening + 1:stop])
                    document(start, name, "record", type_params + [param_name(x) for x in components])
                    layout(opening, stop, name)
                else:
                    issue(True, "CODE-004", path, line(text, start), "Review record components: " + name)
            else:
                document(start, name, "type", type_params)
            for role in ("config", "property"):
                for annotation in rules[role + ".annotations"].split(","):
                    simple = annotation.rsplit(".", 1)[-1]
                    if re.search(r"@" + re.escape(simple) + r"\b", text[max(0, start - 300):typ.start]):
                        if not name.endswith(rules[role + ".suffix"]):
                            issue(False if annotation in src.imports else True, "CFG-001", path,
                                  line(text, start), "Check " + role + " suffix: " + name)
            for member in src.members(typ):
                pos = member.start
                if member.method:
                    params = split_params(member.params)
                    names = [param_name(p) for p in params]
                    before = member.header.split("(", 1)[0].strip()
                    returns = member.name != name and not re.search(r"\bvoid\s+" + re.escape(member.name) + r"$", before)
                    thrown = re.search(r"\bthrows\s+([\w.,\s]+)$", member.header)
                    exceptions = [x.strip() for x in thrown.group(1).split(",")] if thrown else []
                    document(pos, member.name, "method", names, returns, exceptions)
                    method_name = re.search(r"\b" + re.escape(member.name) + r"\s*\(", src.code[pos:member.end])
                    opening = pos + method_name.end() - 1 if method_name else -1
                    if opening >= 0:
                        stop = closing(src.code, opening, "(", ")")
                        if stop >= 0:
                            layout(opening, stop, member.name)
                else:
                    document(pos, member.name, "enum-value" if member.enum_value else "field")
        for match in re.finditer(r"\b(?:public|protected|private)\s+[^;{}()\n]*\b\w+\s*,\s*\w+\s*;", src.code):
            issue(False, "CODE-004", path, line(text, match.start()), "Declare each field separately")
    violations = sum(f[0] == "VIOLATION" for f in findings)
    for finding in findings[args.offset:args.offset + args.limit]:
        print("\t".join(finding))
    if args.offset + args.limit < len(findings):
        print(f"NEXT --offset {args.offset + args.limit} --limit {args.limit}")
    print(f"SUMMARY files={len(files)} violations={violations} review={len(findings)-violations} offset={args.offset} limit={args.limit}")
    return 1 if violations else 3 if findings else 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    try:
        sys.exit(main())
    except (OSError, ValueError) as error:
        print("ERROR", error, file=sys.stderr)
        sys.exit(2)
