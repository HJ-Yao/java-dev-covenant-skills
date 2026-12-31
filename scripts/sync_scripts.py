"""Synchronize shared scripts into independently installable skills."""
import argparse
import sys
from pathlib import Path


def main():
    parser = argparse.ArgumentParser()
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--check", action="store_true")
    group.add_argument("--sync", action="store_true")
    args = parser.parse_args()
    root = Path(__file__).resolve().parent
    skills = root.parent / "skills"
    count = changed = 0
    for skill in sorted(skills.iterdir()):
        if skill.is_symlink() or not skill.is_dir() or not (skill / "SKILL.md").is_file():
            continue
        count += 1
        destination = skill / "scripts"
        shared = ["rules.py", "routes.properties"]
        if skill.name in {"java-coding-conventions", "java-ddd-team-covenant"}:
            shared.append("java_source.py")
        if destination.is_symlink():
            raise OSError("Cannot sync linked directory: " + str(destination))
        for name in shared:
            source, target = root / name, destination / name
            if target.is_symlink():
                raise OSError("Cannot sync linked file: " + str(target))
            expected = source.read_bytes()
            if target.is_file() and target.read_bytes() == expected:
                continue
            changed += 1
            print(skill.name + "/" + name)
            if args.sync:
                destination.mkdir(parents=True, exist_ok=True)
                target.write_bytes(expected)
    print(f"skills={count} {'stale' if args.check else 'updated'}={changed}")
    return 1 if not count or args.check and changed else 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    try:
        sys.exit(main())
    except OSError as error:
        print("ERROR", error, file=sys.stderr)
        sys.exit(2)
