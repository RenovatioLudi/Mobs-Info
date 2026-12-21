"""gen.py <out> [<mc>...]: writes each version's tree to <out>/<mc>/ from src/ and versions/ (default: every version in
versions.txt). Refuses to write into a folder that is not empty."""
import os, sys, stat
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import pp

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def walk(top):
    for d, _, fs in os.walk(top):
        for f in fs:
            full = os.path.join(d, f)
            yield os.path.relpath(full, top).replace(os.sep, "/"), full


def generate(out, v):
    rules = pp.read_only(open(os.path.join(HERE, "only.txt")).read())
    files = {}
    for rel, full in walk(os.path.join(HERE, "src")):
        if v in pp.presence(rel, rules):
            files[rel] = (pp.process(open(full, "rb").read(), rel, v), os.stat(full).st_mode)
    vdir = os.path.join(HERE, "versions", v)
    for rel, full in walk(vdir):
        files[rel] = (open(full, "rb").read(), os.stat(full).st_mode)
    for rel, (data, mode) in files.items():
        dst = os.path.join(out, rel)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        with open(dst, "wb") as f:
            f.write(data)
        os.chmod(dst, stat.S_IMODE(mode))
    return len(files)


if __name__ == "__main__":
    out = sys.argv[1]
    for v in sys.argv[2:] or pp.VERSIONS:
        d = os.path.join(out, v)
        if os.path.exists(d) and os.listdir(d):
            sys.exit("not empty: " + d)
        print(v, generate(d, v), "files")
