"""Conservative Java source indexing for the read-only checks. No Java runtime required."""
import re
from dataclasses import dataclass

LEX = re.compile(r'//[^\r\n]*|/\*[\s\S]*?\*/|"""[\s\S]*?"""|"(?:\\.|[^"\\])*"|'
                 r"'(?:\\.|[^'\\])*'", re.M)
IDENT = r"[A-Za-z_$][\w$]*"


def mask(text):
    """Blank comments and literals while preserving offsets and line numbers."""
    return LEX.sub(lambda m: re.sub(r"[^\r\n]", " ", m.group()), text)


def closing(code, start, opening="{", end="}"):
    depth = 0
    for i in range(start, len(code)):
        if code[i] == opening:
            depth += 1
        elif code[i] == end:
            depth -= 1
            if depth == 0:
                return i
    return -1


def line(text, pos):
    return text.count("\n", 0, max(0, pos)) + 1


@dataclass
class Type:
    name: str
    kind: str
    start: int
    body: int
    end: int
    header: str


@dataclass
class Member:
    name: str
    start: int
    end: int
    header: str
    params: str = ""
    method: bool = False
    enum_value: bool = False


def split_params(text):
    parts, start, depth = [], 0, 0
    for i, c in enumerate(text):
        if c in "(<[":
            depth += 1
        elif c in ")>]":
            depth = max(0, depth - 1)
        elif c == "," and not depth:
            parts.append(text[start:i].strip())
            start = i + 1
    if text[start:].strip():
        parts.append(text[start:].strip())
    return parts


def param_name(value):
    value = re.sub(r"@" + IDENT + r"(?:\([^)]*\))?", "", value)
    names = re.findall(IDENT, value)
    return names[-1] if names else ""


class Source:
    def __init__(self, text):
        self.text = text
        self.code = mask(text)
        pkg = re.search(r"\bpackage\s+([\w.]+)\s*;", self.code)
        self.package = pkg.group(1) if pkg else ""
        self.imports = set(re.findall(r"\bimport\s+(?:static\s+)?([\w.*]+)\s*;", self.code))
        self.types = []
        self.problems = []
        depth = 0
        for c in self.code:
            if c == "{":
                depth += 1
            elif c == "}":
                depth -= 1
                if depth < 0:
                    self.problems.append("Unmatched closing brace")
                    break
        if depth:
            self.problems.append("Unbalanced braces")
        pattern = r"\b(class|interface|enum|record|@interface)\s+(" + IDENT + r")\b"
        for match in re.finditer(pattern, self.code):
            if match.start() and self.code[match.start() - 1] == ".":
                continue
            body = self.code.find("{", match.end())
            if body < 0:
                continue
            end = closing(self.code, body)
            if end >= 0:
                self.types.append(Type(match.group(2), match.group(1), match.start(), body, end,
                                       self.code[match.start():body]))
        # Anonymous class bodies contain methods but have no named type declaration.
        for match in re.finditer(r"\bnew\s+[\w.]+(?:\s*<[^;{}()]*>)?\s*\(", self.code):
            opening = self.code.find("(", match.start(), match.end())
            stop = closing(self.code, opening, "(", ")")
            if stop < 0:
                continue
            body = stop + 1
            while body < len(self.code) and self.code[body].isspace():
                body += 1
            if body >= len(self.code) or self.code[body] != "{":
                continue
            end = closing(self.code, body)
            if end >= 0:
                self.types.append(Type("", "anonymous", match.start(), body, end, ""))

    def doc(self, pos):
        before = self.text[:pos]
        # Modifiers and annotations may sit between a doc comment and declaration.
        matches = list(re.finditer(r"/\*\*[\s\S]*?\*/", before))
        if not matches:
            return ""
        m = matches[-1]
        tail = before[m.end():]
        if re.fullmatch(r"\s*(?:(?:public|private|protected|static|final|abstract|sealed|non-sealed|default|synchronized|native|transient|volatile)\s+|@[\w.]+(?:\([^)]*\))?\s*)*", tail):
            return m.group()
        return ""

    def members(self, typ):
        """Index top-level members. Unrecognized constructs remain for manual review."""
        code = self.code
        start, i = typ.body + 1, typ.body + 1
        if typ.kind == "enum":
            # Enum constants end at the first semicolon outside argument lists.
            while i < typ.end:
                if code[i] == "(":
                    stop = closing(code, i, "(", ")")
                    if stop < 0:
                        return
                    i = stop + 1
                    continue
                if code[i] == "{":
                    stop = closing(code, i)
                    if stop < 0:
                        return
                    i = stop + 1
                    continue
                if code[i] in ",;":
                    raw = code[start:i]
                    match = re.search(r"(" + IDENT + r")\s*(?:\(|$)", raw.strip())
                    if match:
                        pos = start + len(raw) - len(raw.lstrip())
                        yield Member(match.group(1), pos, i, raw.strip(), enum_value=True)
                    start = i + 1
                    if code[i] == ";":
                        i += 1
                        break
                i += 1
            else:
                return
        while i < typ.end:
            c = code[i]
            if c == "(":
                close = closing(code, i, "(", ")")
                if close < 0:
                    return
                i = close + 1
                continue
            if c in ";{":
                header = code[start:i].strip()
                leading = len(code[start:i]) - len(code[start:i].lstrip())
                pos = start + leading
                # Skip annotations with argument lists before identifying a method.
                cleaned = re.sub(r"@[\w.]+(?:\([^)]*\))?\s*", "", header)
                method = re.search(r"\b(" + IDENT + r")\s*\(([\s\S]*)\)\s*(?:throws\s+[\w.,\s]+)?$", cleaned)
                if method and "=" not in cleaned.split("(", 1)[0]:
                    yield Member(method.group(1), pos, i, header, method.group(2), True)
                elif typ.kind == "record" and re.fullmatch(r"(?:(?:public|private|protected)\s+)*" + re.escape(typ.name), cleaned):
                    yield Member(typ.name, pos, i, header, method=True)
                elif c == ";" and cleaned and not re.search(r"\b(class|interface|enum|record)\b", cleaned):
                    name = re.search(r"(" + IDENT + r")\s*(?:=[\s\S]*)?$", cleaned)
                    if name:
                        yield Member(name.group(1), pos, i, header)
                if c == "{":
                    end = closing(code, i)
                    if end < 0:
                        return
                    i = end
                start = i + 1
            i += 1
