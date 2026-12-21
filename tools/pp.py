"""The single tree's preprocessor (shared by gen.py, merge.py and add_version.py).

Source layout (the template folder):
  versions.txt            the Minecraft versions, oldest first: "<mc> <its generated tree, relative to this folder>"
  src/<path>              one file for every version, either plain or with version blocks (below)
  versions/<mc>/<path>    a whole file for one version only; replaces src/<path> for that version
  only.txt                lines "<path or dir/> <mc> <mc>...": src files that exist only in the versions named
                          (every other src file is in every version)

Version blocks, in .java/.gradle files with the prefix //# and in .toml/.properties/.cfg/.yml/.accesswidener files
with the prefix #?. A block line may be indented; it is removed from the output together with the branches that do
not apply. Branches are tested in order and the first that matches wins:
  //#if <cond>      //#elif <cond>      //#else      //#endif
<cond> is one or more terms separated by spaces, any of which may match: an exact version (1.20.1), or >=, >, <=, <
and a version, in the order of versions.txt. Blocks do not nest.
All work is on bytes, so line endings and a missing last newline come out exactly as written.
"""
import os, re

_HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
_ROWS = [l.split() for l in open(os.path.join(_HERE, "versions.txt")) if l.strip() and not l.startswith("#")]
VERSIONS = [r[0] for r in _ROWS]
# where each version's generated tree lives, relative to this folder (versions.txt, second column)
TREES = {r[0]: r[1] for r in _ROWS if len(r) > 1}
RANK = {v: i for i, v in enumerate(VERSIONS)}
PREFIX = {".java": b"//#", ".gradle": b"//#", ".toml": b"#?", ".properties": b"#?", ".cfg": b"#?",
          ".yml": b"#?", ".accesswidener": b"#?"}


def prefix_of(path):
    for ext, p in PREFIX.items():
        if path.endswith(ext):
            return p
    return None


def split_lines(data):
    parts = data.split(b"\n")
    lines = [p + b"\n" for p in parts[:-1]]
    if parts[-1]:
        lines.append(parts[-1])
    return lines


def matches(cond, v):
    terms = cond.split()
    if not terms:
        raise ValueError("empty condition")
    for t in terms:
        m = re.fullmatch(r"(>=|<=|>|<)?(\S+)", t)
        op, ver = m.group(1), m.group(2)
        if ver not in RANK:
            raise ValueError("unknown version %r" % ver)
        a, b = RANK[v], RANK[ver]
        if (op is None and a == b) or (op == ">=" and a >= b) or (op == "<=" and a <= b) or \
                (op == ">" and a > b) or (op == "<" and a < b):
            return True
    return False


def directive(line, prefix):
    s = line.strip()
    if not s.startswith(prefix):
        return None
    m = re.fullmatch(rb"(if|elif|else|endif)\b\s*(.*)", s[len(prefix):])
    if not m:
        raise ValueError("bad block line: %r" % line)
    return m.group(1).decode(), m.group(2).decode()


def process(data, path, v):
    """The bytes of src file `path` as version `v` sees them."""
    prefix = prefix_of(path)
    if prefix is None:
        return data
    out, state = [], None  # state: None outside a block, else [taken_already, active, seen_else, start_line]
    for n, line in enumerate(split_lines(data), 1):
        d = directive(line, prefix)
        if d is None:
            if state is None or state[1]:
                out.append(line)
            continue
        kind, cond = d
        where = "%s:%d" % (path, n)
        if kind == "if":
            if state is not None:
                raise ValueError(where + ": blocks do not nest")
            act = matches(cond, v)
            state = [act, act, False, n]
        elif state is None:
            raise ValueError(where + ": %s outside a block" % kind)
        elif kind == "elif":
            if state[2]:
                raise ValueError(where + ": elif after else")
            act = not state[0] and matches(cond, v)
            state[0] |= act; state[1] = act
        elif kind == "else":
            if state[2] or cond:
                raise ValueError(where + ": bad else")
            state[2] = True; state[1] = not state[0]; state[0] = True
        else:
            if cond:
                raise ValueError(where + ": text after endif")
            state = None
    if state is not None:
        raise ValueError("%s: block from line %d not closed" % (path, state[3]))
    return b"".join(out)


def read_only(text):
    rules = []
    for line in text.splitlines():
        line = line.split("#", 1)[0].strip()
        if line:
            path, *vs = line.split()
            for x in vs:
                if x not in RANK:
                    raise ValueError("only.txt: unknown version " + x)
            rules.append((path, set(vs)))
    return rules


def presence(path, rules):
    for p, vs in rules:
        if path == p or (p.endswith("/") and path.startswith(p)):
            return vs
    return set(VERSIONS)
