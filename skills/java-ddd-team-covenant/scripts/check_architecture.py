"""Check Maven module and Java package boundaries without a JDK."""
import argparse
import os
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path
from java_source import Source, line
from rules import properties


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("root", type=Path)
    parser.add_argument("--limit", type=int, default=20)
    parser.add_argument("--offset", type=int, default=0)
    args = parser.parse_args()
    root = args.root.resolve(strict=True)
    if args.limit < 1 or args.offset < 0:
        raise ValueError("Invalid pagination")
    policy = properties(Path(__file__).with_name("architecture.properties"))
    findings, modules, visited, sources, owners, edges, components = [], {}, set(), [], {}, [], []

    def words(key):
        return set(policy[key].split())

    def issue(review, rule, file, ln, reason):
        item = ("REVIEW" if review else "VIOLATION", "ARCH-" + rule,
                f"{file.relative_to(root).as_posix()}:{ln}", reason)
        if item not in findings:
            findings.append(item)

    def read_pom(file):
        if file in visited:
            return
        visited.add(file)
        tree = ET.parse(file).getroot()
        for element in tree.iter():
            element.tag = element.tag.split("}")[-1]
        def val(path, default=""):
            return tree.findtext(path, default=default).strip()
        group = val("groupId", val("parent/groupId"))
        artifact = val("artifactId")
        identity = group + ":" + artifact
        layer = next((l for l in sorted(words("layers")) if artifact == l or artifact.endswith("-" + l)), "")
        children = [n.text.strip() for n in tree.findall("modules/module") if n.text]
        if not group or not artifact or identity in modules or "$" in identity:
            issue(True, "001", file, 1, "Missing, dynamic or duplicate module coordinates")
        if not layer and val("packaging") != "pom" and not children:
            issue(True, "001", file, 1, "Unknown module responsibility: " + artifact)
        dependencies = []
        for dep in tree.findall("dependencies/dependency"):
            g = (dep.findtext("groupId") or "").strip().replace("\x24{project.groupId}", group).replace("\x24{pom.groupId}", group)
            a = (dep.findtext("artifactId") or "").strip()
            dependencies.append((g + ":" + a, (dep.findtext("scope") or "compile").strip()))
        modules[identity] = (file, layer, dependencies)
        if tree.find("profiles") is not None or tree.find("build/sourceDirectory") is not None:
            issue(True, "002", file, 1, "Confirm effective Maven profiles or source roots")
        for child in children:
            target = (file.parent / child).resolve()
            if target.is_dir():
                target /= "pom.xml"
            if not target.is_relative_to(root) or not target.is_file():
                issue(True, "001", file, 1, "Cannot read module " + child)
            else:
                read_pom(target)

    read_pom(root / "pom.xml")
    present = {layer for _, layer, _ in modules.values()}
    for layer in sorted(words("layers") - present):
        issue(True, "001", root / "pom.xml", 1, "Unrecognized module: " + layer)
    direct = {}
    for identity, (file, layer, deps) in modules.items():
        direct[identity] = set()
        for target, scope in deps:
            if "$" in target or "$" in scope:
                issue(True, "002", file, 1, "Resolve dependency " + target)
            if target not in modules:
                continue
            target_layer = modules[target][1]
            edges.append((identity, target, file))
            if layer and target_layer and scope != "test" and target_layer not in words("allow." + layer):
                issue(False, "002", file, 1, "Maven dependency " + identity + " -> " + target)
            if scope not in {"test", "runtime", "import"}:
                direct[identity].add(target)
        srcroot = file.parent / "src/main/java"
        if not srcroot.is_dir():
            continue
        for folder, dirs, names in os.walk(srcroot, followlinks=False):
            here = Path(folder)
            dirs[:] = sorted(d for d in dirs if not (here / d).is_symlink())
            for name in sorted(names):
                path = here / name
                if path.is_symlink() or not name.endswith(".java"):
                    continue
                src = Source(path.read_text(encoding="utf-8-sig"))
                if here.relative_to(srcroot).as_posix().replace("/", ".") != src.package:
                    issue(False, "010", path, 1, "Package and source path differ")
                relative = ""
                if layer:
                    segment = policy["package." + layer]
                    parts = src.package.split(".")
                    if segment not in parts:
                        issue(False, "001", path, 1, "Missing package segment " + segment)
                    else:
                        relative = ".".join(parts[parts.index(segment):])
                def below(value, prefix):
                    return value == prefix or value.startswith(prefix + ".")
                parts = relative.split(".")
                if below(relative, policy["adapter"]):
                    if len(parts) < 4 or parts[3] not in words("adapter.roles") or (
                            len(parts) > 4 and parts[3] in words("flat.roles")):
                        issue(False, "003", path, 1, "Adapter package: " + relative)
                elif below(relative, policy["dao"]):
                    if len(parts) not in (4, 5) or parts[-1] not in words("dao.roles"):
                        issue(False, "003", path, 1, "DAO package: " + relative)
                    elif len(parts) == 5:
                        issue(True, "003", path, 1, "Confirm logical data source: " + relative)
                elif below(relative, policy["config"]):
                    if len(parts) > 2 and relative != policy["config"] + "." + policy["property"]:
                        issue(False, "003", path, 1, "Configuration package: " + relative)
                elif below(relative, policy["component"]):
                    if len(parts) < 3 or any(p in words("component.prohibited") for p in parts[2:4]):
                        issue(False, "006", path, 1, "Component package: " + relative)
                    elif len(parts) > 4 or len(parts) == 4 and parts[3] not in words("component.subpackages"):
                        issue(True, "010", path, 1, "Confirm independent component capability")
                for problem in src.problems:
                    issue(True, "010", path, 1, problem + "; verify with project compiler")
                for typ in src.types:
                    if not typ.name:
                        continue
                    if relative:
                        # Only annotations immediately preceding the declaration are considered.
                        prefix = src.code[:typ.start]
                        boundary = max(prefix.rfind(";"), prefix.rfind("{"), prefix.rfind("}"))
                        before = prefix[boundary + 1:]
                        for role in ("config", "property"):
                            expected = policy["config.package"] + (r"\.property" if role == "property" else "")
                            for annotation in words(role + ".annotations"):
                                simple = annotation.rsplit(".", 1)[-1]
                                if not re.search(r"@(?:[\w.]+\.)?" + re.escape(simple) + r"\b", before):
                                    continue
                                if not re.fullmatch(expected, relative):
                                    known = annotation in src.imports or "@" + annotation in before
                                    issue(not known, "003", path, line(src.text, typ.start),
                                          "Confirm configuration location " + typ.name)
                    owners[src.package + "." + typ.name] = (identity, layer, relative)
                owners[src.package + ".*"] = (identity, layer, relative)
                sources.append((path, identity, layer, relative, src))
    if not sources:
        issue(True, "010", root / "pom.xml", 1, "No production Java sources")
    for path, identity, layer, relative, src in sources:
        qualified = set(re.findall(r"\b(?:[a-z_][\w$]*\.)+[A-Z][\w$]*(?:\.[\w$]+)*", src.code))
        for reference in sorted(src.imports | qualified):
            name = reference
            while name not in owners and "." in name:
                name = name.rsplit(".", 1)[0]
            if name not in owners:
                continue
            target, target_layer, target_relative = owners[name]
            if not layer or not target_layer:
                continue
            if relative.startswith(policy["component"] + "."):
                if target_relative.startswith(policy["component"] + "."):
                    left, right = relative.split("."), target_relative.split(".")
                    if len(left) >= 3 and len(right) >= 3 and left[2] != right[2]:
                        components.append((left[2], right[2], path))
                elif target_layer not in words("component.allow"):
                    issue(False, "006", path, 1, "Component dependency: " + reference)
            if target == identity:
                left, right = relative.split("."), target_relative.split(".")
                if relative.startswith("domain.") and target_relative.startswith("domain.") and (
                        len(left) > 1 and len(right) > 2 and left[1] != right[1] and right[2] in words("context.internal")):
                    issue(False, "002", path, 1, "Cross-context dependency: " + reference)
            elif target_layer not in words("allow." + layer):
                issue(False, "002", path, 1, "Source dependency: " + reference)
            elif target not in direct.get(identity, set()):
                issue(True, "002", path, 1, "Confirm direct Maven dependency: " + reference)

    def cycles(graph_edges, rule):
        graph = {}
        for a, b, _ in graph_edges:
            graph.setdefault(a, set()).add(b)
        for a, b, file in graph_edges:
            todo, seen = [b], set()
            while todo:
                node = todo.pop()
                if node == a:
                    issue(False, rule, file, 1, "Dependency cycle " + a + " -> " + b)
                    break
                if node not in seen:
                    seen.add(node)
                    todo.extend(graph.get(node, ()))
    cycles(edges, "002")
    cycles(components, "006")
    for finding in findings[args.offset:args.offset + args.limit]:
        print("\t".join(finding))
    if args.offset + args.limit < len(findings):
        print(f"NEXT --offset {args.offset + args.limit} --limit {args.limit}")
    violations = sum(f[0] == "VIOLATION" for f in findings)
    print(f"SUMMARY files={len(visited)+len(sources)} violations={violations} review={len(findings)-violations} "
          f"poms={len(visited)} java={len(sources)}")
    return 1 if violations else 3 if findings else 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    try:
        sys.exit(main())
    except (OSError, ValueError, KeyError, ET.ParseError) as error:
        print("ERROR", error, file=sys.stderr)
        sys.exit(2)
