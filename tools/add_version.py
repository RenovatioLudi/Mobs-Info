"""add_version.py <new> --like <old>: adds a Minecraft version to the single tree that starts as an exact copy of
what <old> sees. <new> must be newer than every version in versions.txt.

- versions.txt gets <new> as its last line, with Versions/<new> as its tree.
- Every version-block condition that matches <old> but would not match <new> (an exact "26.2", a "<=26.2") gets
  " <new>" added, so <new> takes the same branch as <old> everywhere. Conditions like ">=26.1.2" already match it.
- only.txt rules that name <old> also name <new>.
- versions/<old>/ is copied to versions/<new>/.
Then it generates both versions into a temporary folder and checks they are identical, file for file. Nothing is
written unless that check passes (the changes are made on a copy first)."""
import os, re, sys, shutil, tempfile, filecmp
HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(HERE, "tools"))


def main():
    if len(sys.argv) != 4 or sys.argv[2] != "--like":
        sys.exit(__doc__)
    new, old = sys.argv[1], sys.argv[3]
    import pp
    if old not in pp.VERSIONS:
        sys.exit("unknown version " + old)
    if new in pp.VERSIONS:
        sys.exit(new + " is already a version")
    work = tempfile.mkdtemp(prefix="addver-")
    try:
        for part in ("src", "versions", "tools"):
            shutil.copytree(os.path.join(HERE, part), os.path.join(work, part))
        for f in ("only.txt", "versions.txt"):
            shutil.copy2(os.path.join(HERE, f), os.path.join(work, f))
        with open(os.path.join(work, "versions.txt"), "a") as f:
            f.write("%s Versions/%s\n" % (new, new))
        sys.path.insert(0, os.path.join(work, "tools"))
        for m in [m for m in sys.modules if m in ("pp", "gen")]:
            del sys.modules[m]
        import pp as pp
        changed = 0
        for d, _, fs in os.walk(os.path.join(work, "src")):
            for name in fs:
                full = os.path.join(d, name)
                rel = os.path.relpath(full, os.path.join(work, "src"))
                prefix = pp.prefix_of(rel)
                if prefix is None:
                    continue
                data = open(full, "rb").read()
                out = []
                for line in pp.split_lines(data):
                    dv = pp.directive(line, prefix)
                    if dv and dv[0] in ("if", "elif"):
                        a, b = pp.matches(dv[1], old), pp.matches(dv[1], new)
                        if a and not b:
                            body = line.rstrip(b"\r\n")
                            line = body + b" " + new.encode() + line[len(body):]
                            changed += 1
                        elif b and not a:
                            sys.exit("%s: condition %r matches %s but not %s" % (rel, dv[1], new, old))
                    out.append(line)
                new_data = b"".join(out)
                if new_data != data:
                    open(full, "wb").write(new_data)
        only = open(os.path.join(work, "only.txt")).read().split("\n")
        only = [l + " " + new if not l.startswith("#") and old in l.split()[1:] else l for l in only]
        open(os.path.join(work, "only.txt"), "w").write("\n".join(only))
        if os.path.isdir(os.path.join(work, "versions", old)):
            shutil.copytree(os.path.join(work, "versions", old), os.path.join(work, "versions", new))
        # proof: <new> generated from the changed tree == <old> generated from the original tree
        import gen
        gen.HERE = work
        g_new = os.path.join(work, "gen-new"); gen.generate(g_new, new)
        gen.HERE = HERE
        for m in ("pp",):
            del sys.modules[m]
        sys.path.remove(os.path.join(work, "tools"))
        g_old = os.path.join(work, "gen-old")
        import subprocess
        subprocess.run([sys.executable, os.path.join(HERE, "tools", "gen.py"), g_old, old], check=True,
                       stdout=subprocess.DEVNULL)
        diffs = compare(g_new, os.path.join(g_old, old))
        if diffs:
            print("NOT ADDED: %s would differ from %s:" % (new, old))
            for x in diffs[:40]:
                print("   ", x)
            sys.exit(1)
        # also: every existing version still generates exactly as before
        subprocess.run([sys.executable, os.path.join(HERE, "tools", "gen.py"), os.path.join(work, "before")],
                       check=True, stdout=subprocess.DEVNULL)
        gen.HERE = work
        for v in pp.VERSIONS[:-1]:
            gen.generate(os.path.join(work, "after", v), v)
            d = compare(os.path.join(work, "after", v), os.path.join(work, "before", v))
            if d:
                print("NOT ADDED: %s would change:" % v, *d[:20], sep="\n    "); sys.exit(1)
        for part in ("src", "versions"):
            shutil.rmtree(os.path.join(HERE, part))
            shutil.copytree(os.path.join(work, part), os.path.join(HERE, part))
        for f in ("only.txt", "versions.txt"):
            shutil.copy2(os.path.join(work, f), os.path.join(HERE, f))
        print("ADDED %s as a copy of %s: %d conditions extended; %s generates identical to %s, and %s are unchanged."
              % (new, old, changed, new, old, ", ".join(pp.VERSIONS[:-1])))
    finally:
        shutil.rmtree(work, ignore_errors=True)


def compare(a, b):
    out = []
    fa = {os.path.relpath(os.path.join(d, f), a) for d, _, fs in os.walk(a) for f in fs}
    fb = {os.path.relpath(os.path.join(d, f), b) for d, _, fs in os.walk(b) for f in fs}
    out += ["only in new: " + p for p in sorted(fa - fb)] + ["missing in new: " + p for p in sorted(fb - fa)]
    for p in sorted(fa & fb):
        pa, pb = os.path.join(a, p), os.path.join(b, p)
        if not filecmp.cmp(pa, pb, shallow=False) or os.access(pa, os.X_OK) != os.access(pb, os.X_OK):
            out.append("differs: " + p)
    return out


if __name__ == "__main__":
    main()
