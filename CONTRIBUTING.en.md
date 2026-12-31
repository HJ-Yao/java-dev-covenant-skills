# Contributing

[简体中文](CONTRIBUTING.md) | **English**

You can contribute to Java Dev Covenant Skills by reporting problems, improving documentation, fixing rules, or adding skills.

Start with the [README](README.en.md) to understand the available skills and their scope. Each skill uses `SKILL.md` as its entry point, with detailed rules in its `references` directory.

## Reporting Problems and Suggesting Changes

Search existing [Issues](https://github.com/HJ-Yao/java-dev-covenant-skills/issues) and [Pull Requests](https://github.com/HJ-Yao/java-dev-covenant-skills/pulls) before opening a new discussion.

- **Report a bug**: Use the “缺陷反馈” (Bug report) template. Include the skill's commit SHA or tag, relevant tools and environment, minimal reproduction steps, actual results, and expected results. Include the rule ID if you can identify it.
- **Change a rule or add a skill**: Use the “规则变更” (Rule change) template. Describe the problem, proposed solution, applicability conditions, compatibility impact, and verification approach. Discuss changes to layering, naming, or dependency directions before implementing them.
- **Fix typos, links, or formatting**: You can submit a PR directly without opening an issue first.

Use sanitized, minimal reproduction snippets. Remove credentials, personal information, and code or data you do not have permission to share.

## Submitting Changes

### 1. Prepare a Branch

If you do not have write access, fork this repository on GitHub and clone your fork. Replace `YOUR_USERNAME` with your GitHub username:

```shell
git clone https://github.com/YOUR_USERNAME/java-dev-covenant-skills.git
cd java-dev-covenant-skills
git remote add upstream https://github.com/HJ-Yao/java-dev-covenant-skills.git
git fetch upstream
git switch -c docs/clarify-rule upstream/main
```

`origin` points to your fork, and `upstream` points to this repository. If you already have a clone, check the URLs with `git remote -v` before adding a remote.

Contributors with write access can create a topic branch directly from the latest main branch of this repository:

```shell
git fetch origin
git switch -c docs/clarify-rule origin/main
```

Use a `docs/`, `fix/`, `feat/`, or `refactor/` branch prefix appropriate to the change. Keep each PR focused on one problem and avoid unrelated refactoring or formatting changes.

### 2. Make and Verify Changes

- Follow the existing document structure and rule IDs. When changing a rule, update related sections, entry-point routing, names, links, and conflicting conditions.
- State the rule's trigger conditions, expected behavior, and verification approach. Use examples to explain rules without making one project's business model a requirement for all projects.
- Link to external sources and distinguish their requirements from this repository's team conventions.
- When adding a skill, include a complete `SKILL.md`, required references, and a license, and add an entry to the README.
- Use UTF-8, LF line endings, and a final newline for Markdown. Check relative links, heading anchors, tables, code blocks, and architecture diagram rendering.

Edit the shared reader in `scripts/rules.py` and shared routing in `scripts/routes.properties` and run `python scripts/sync_scripts.py --sync` from the repository root with Python 3.9+. Include the distributed copies in the same PR. When changing a check, update its rule and settings together. Verify a passing case, a violation and an ambiguous case.

Keep metadata next to the Markdown section. Give each unit a stable `id`, a `phase` and an `on` expression. Commas mean any alternative, `+` means all facts in the alternative, and `*` applies whenever its owner is active. List local prerequisites in `needs` and automated evidence in `check`. Every unit requires semantic review. Verify positive, negative and stale-evidence cases with `plan`, `read`, `record` and `report`. Use `--check` on each installed planner to validate the graph.

Before committing, run:

```shell
git diff --check
python scripts/sync_scripts.py --check
```

For wording or formatting changes, checking content, links, and rendering is sufficient. For rule changes that affect agent decisions or generated output, also use a minimal task to verify behavior before and after the change. Include the task, results, and versions in the PR. If generated code is involved, record the compilation or tests actually run. Explain any verification you could not complete.

### 3. Commit and Push

Stage the files for this change with `git add`, review the staged changes with `git diff --cached`, then commit and push your topic branch:

```shell
git commit -m "docs: clarify rule applicability"
git push -u origin docs/clarify-rule
```

Use `type: description` for commit titles and describe the specific change, for example, `fix: align configuration class placement rules`. Do not commit credentials, IDE settings, build output, or temporary files.

### 4. Open a Pull Request

Open a PR against this repository's `main` branch. Follow the [PR template](.github/PULL_REQUEST_TEMPLATE.md) to describe the change, verification results, and compatibility impact.

- Open a draft PR if discussion or verification is still in progress, then mark it ready for review when it is complete.
- Link related issues. Use `Closes #number` when the PR fully resolves an issue.
- Push review updates to the same branch; the PR updates automatically.
- If relevant changes land on the main branch during review, synchronize your branch and recheck the affected content.

Maintainers merge approved changes, using squash merge by default. You can delete the topic branch after it is merged.

## License

Submit only content you have the right to contribute and that can be distributed under this repository's [MIT License](LICENSE). Preserve required attribution and license notices when using third-party content.
