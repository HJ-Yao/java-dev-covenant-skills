"""Check test placement, naming and optional Maven report evidence."""
import argparse
import os
import re
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path
from java_source import Source, line

MARKERS = {"Test", "RepeatedTest", "ParameterizedTest", "TestFactory", "TestTemplate", "Testable"}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("root", type=Path)
    parser.add_argument("--reports", action="store_true")
    parser.add_argument("--limit", type=int, default=20)
    parser.add_argument("--offset", type=int, default=0)
    args = parser.parse_args()
    root = args.root.resolve(strict=True)
    if not root.is_dir() or args.limit < 1 or args.offset < 0:
        raise ValueError("Invalid root or pagination")
    findings, sources, reports = [], [], []
    production, apps, tests = defaultdict(list), defaultdict(list), {}
    changed = defaultdict(int)

    def issue(review, file, reason, ln=1):
        name = file.relative_to(root).as_posix() if file != root else "."
        findings.append(("REVIEW" if review else "VIOLATION", "VER-003", f"{name}:{ln}", reason))

    def module(file):
        parts = file.relative_to(root).parts
        return root.joinpath(*parts[:parts.index("src")]) if "src" in parts else None

    for folder, dirs, files in os.walk(root, followlinks=False):
        here = Path(folder)
        dirs[:] = sorted(d for d in dirs if d not in {".git", ".gradle", ".idea", ".svn", "build", "out", "node_modules"}
                         and (args.reports or d != "target") and not (here / d).is_symlink()
                         and not (here.name == "target" and d not in {"surefire-reports", "failsafe-reports"}))
        for name in sorted(files):
            file = here / name
            if file.is_symlink():
                continue
            if args.reports and name.startswith("TEST-") and name.endswith(".xml") and here.name in {"surefire-reports", "failsafe-reports"}:
                reports.append(file)
                continue
            mod = module(file)
            if name == "pom.xml":
                changed[here] = max(changed[here], file.stat().st_mtime_ns)
            if mod is None:
                continue
            relative = file.relative_to(mod).as_posix()
            changed[mod] = max(changed[mod], file.stat().st_mtime_ns)
            if name.endswith(".java"):
                sources.append(file)
            elif relative.startswith("src/test/java/"):
                issue(True, file, "Test resource belongs in src/test/resources")
    if not sources:
        raise ValueError("No Java sources found under src")
    for file in sources:
        mod = module(file)
        relative = file.relative_to(mod).as_posix()
        main = relative.startswith("src/main/java/")
        test = relative.startswith("src/test/java/")
        src = Source(file.read_text(encoding="utf-8-sig"))
        if main or test:
            base = mod / ("src/main/java" if main else "src/test/java")
            if file.parent.relative_to(base).as_posix().replace("/", ".") != src.package:
                issue(True, file, "Package declaration requires matching directory")
        for typ in src.types:
            methods = set()
            for member in src.members(typ):
                if member.method and any(re.search(r"@" + marker + r"\b", member.header) for marker in MARKERS):
                    methods.add(member.name)
            name = typ.name
            named = name.endswith(("Test", "IT"))
            test_type = bool(methods) or test and (named or any("@" + m in typ.header for m in MARKERS))
            entry = (file, mod, src.package, name, line(src.text, typ.start))
            if main and not test_type:
                production[name].append(entry)
                if "@SpringBootApplication" in src.text[max(0, typ.start - 150):typ.body]:
                    apps[mod].append(entry)
            if not test_type:
                if not main and not test:
                    issue(True, file, "Unrecognized Java source root")
                continue
            if not test:
                issue(False, file, "Test outside src/test/java", entry[-1])
            if re.search(r"\babstract\s+class\b", typ.header) or typ.kind == "interface":
                continue
            if not named:
                issue(False, file, name + " must end in Test or IT", entry[-1])
            if name.endswith("Test") and "@SpringBootTest" in src.text[max(0, typ.start - 150):typ.body]:
                issue(False, file, "Spring context test must use IT", entry[-1])
            if file.name != name + ".java":
                issue(True, file, "Check discovery for secondary type " + name, entry[-1])
            if "@Nested" in src.text[typ.body:typ.end]:
                issue(True, file, "Verify nested test reports separately", entry[-1])
            qualified = (src.package + "." if src.package else "") + name
            tests[(mod, qualified)] = (entry, methods, src.imports)
    matched = 0
    for entry, methods, imports in tests.values():
        file, mod, pkg, name, ln = entry
        target = re.sub(r"(Test|IT)$", "", name)
        candidates = production[target]
        if name == "ApplicationIT" and apps[mod]:
            candidates = apps[mod]
        if len(candidates) > 1:
            local = [c for c in candidates if c[1] == mod and c[2] == pkg]
            imported = [c for c in candidates if c[2] + "." + c[3] in imports]
            candidates = imported or local or [c for c in candidates if c[2] == pkg]
        if len(candidates) != 1:
            issue(True, file, "Confirm component and package for " + name, ln)
            continue
        owner = candidates[0]
        matched += 1
        if owner[1:3] != (mod, pkg):
            issue(False, file, "Test must match " + owner[2] + "." + owner[3], ln)
    if not tests:
        issue(True, root, "No test types identified")
    if args.reports:
        totals = {kind: dict.fromkeys(("passed", "failed", "errors", "skipped", "unverified",
                                      "missingClasses", "missingMethods", "staleReports"), 0)
                  for kind in ("SUREFIRE", "FAILSAFE")}
        reported = defaultdict(set)
        for file in reports:
            kind = "FAILSAFE" if file.parent.name == "failsafe-reports" else "SUREFIRE"
            total = totals[kind]
            mod = file.parent.parent.parent
            if file.stat().st_mtime_ns < max(changed[root], changed[mod]):
                total["staleReports"] += 1
                issue(True, file, "Report older than inputs; excluded")
                continue
            suite = ET.parse(file).getroot()
            if suite.tag != "testsuite":
                raise ValueError("Unexpected report " + str(file))
            cases = suite.findall(".//testcase")
            if not cases:
                issue(True, file, "No test cases")
            actual = dict(tests=len(cases), failures=0, errors=0, skipped=0)
            for case in cases:
                cls = case.get("classname", "").split("$", 1)[0]
                method = re.split(r"[\[(]", case.get("name", ""), maxsplit=1)[0]
                key = (mod, cls)
                known = key in tests
                runner = cls.endswith("IT" if kind == "FAILSAFE" else "Test")
                if not known:
                    issue(True, file, "No source for " + cls + "#" + method)
                elif not runner:
                    issue(False, file, "Wrong runner for " + cls)
                if case.find("failure") is not None:
                    total["failed"] += 1
                    actual["failures"] += 1
                    issue(False, file, "Failed " + cls + "#" + method)
                elif case.find("error") is not None:
                    total["errors"] += 1
                    actual["errors"] += 1
                    issue(False, file, "Error " + cls + "#" + method)
                elif case.find("skipped") is not None or case.get("status") in {"skipped", "notrun", "disabled"}:
                    total["skipped"] += 1
                    actual["skipped"] += 1
                    issue(True, file, "Skipped " + cls + "#" + method)
                elif known and runner and method in tests[key][1]:
                    total["passed"] += 1
                else:
                    total["unverified"] += 1
                    if known and runner:
                        issue(True, file, "Unmatched report case " + cls + "#" + method)
                if known and runner:
                    reported[key].add(method)
            for metric, count in actual.items():
                if metric in suite.attrib and int(suite.attrib[metric]) != count:
                    issue(True, file, "Inconsistent report count for " + metric)
        for key, (entry, methods, _) in tests.items():
            total = totals["FAILSAFE" if entry[3].endswith("IT") else "SUREFIRE"]
            if key not in reported:
                total["missingClasses"] += 1
                issue(True, entry[0], "No current report for " + key[1], entry[-1])
            elif not methods:
                issue(True, entry[0], "Verify inherited or custom test methods", entry[-1])
            else:
                for method in sorted(methods - reported[key]):
                    total["missingMethods"] += 1
                    issue(True, entry[0], "No matching case for " + method, entry[-1])
        for kind, total in totals.items():
            print(kind, " ".join(f"{k}={v}" for k, v in total.items()), sep="\t")
    violations = sum(f[0] == "VIOLATION" for f in findings)
    for finding in findings[args.offset:args.offset + args.limit]:
        print("\t".join(finding))
    if args.offset + args.limit < len(findings):
        print(f"NEXT --offset {args.offset + args.limit} --limit {args.limit}")
    print(f"SUMMARY files={len(sources)} violations={violations} review={len(findings)-violations} "
          f"tests={len(tests)} matched={matched} reports={len(reports) if args.reports else 'off'}")
    return 1 if violations else 3 if findings else 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    try:
        sys.exit(main())
    except (OSError, ValueError, ET.ParseError) as error:
        print("ERROR", error, file=sys.stderr)
        sys.exit(2)
