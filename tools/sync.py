"""sync.py [--check] [--adopt] [<mc>...]: writes each version's generated tree (versions.txt, second column, usually
Versions/<mc>/...) from src/, versions/ and only.txt. tools/build.sh runs it before every build.

The source is src/ and versions/. The trees under Versions/ are output, like build/: an edit made there is lost at the next
sync. So sync first checks that nobody edited them: every file it wrote last time (state/<mc>.sha256) must
still hold what it wrote, and no new source file may have appeared there. If one did, it stops and lists them; move the
change into src/ (or versions/<mc>/), then sync again. Build output and anything else the tree's .gitignore
ignores is left alone.

It writes only files whose bytes or executable bit changed (so Gradle's up-to-date checks still work) and deletes files
it wrote before that the source no longer has.
  --check   only report what it would write or delete and whether anything was edited by hand; change nothing
  --adopt   first run only: take the tree as it is when it is byte-identical to the generated one, and record it
Exit 0 when the trees match the source afterwards (or, with --check, already match), 1 otherwise."""
import os, sys, stat, hashlib, subprocess, tempfile, shutil
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import pp, gen

HERE = gen.HERE
ROOT = HERE  # trees are under this folder (Versions/<mc>)
STATE = os.path.join(HERE, "state")


def sha(path):
    return hashlib.sha256(open(path, "rb").read()).hexdigest()


def source_files(tree):
    """Files in the tree that its .gitignore does not ignore."""
    g = tempfile.mkdtemp()
    try:
        subprocess.run(["git", "init", "-q", "--bare", g], check=True)
        out = subprocess.run(["git", "--git-dir=" + g, "--work-tree=" + tree, "ls-files", "-o", "--exclude-standard",
                              "-z"], check=True, capture_output=True).stdout
    finally:
        shutil.rmtree(g)
    return {p.decode() for p in out.split(b"\0") if p}


def wanted(v):
    """rel -> (bytes, executable) of version v as generated."""
    rules = pp.read_only(open(os.path.join(HERE, "only.txt")).read())
    files = {}
    for rel, full in gen.walk(os.path.join(HERE, "src")):
        if v in pp.presence(rel, rules):
            files[rel] = (pp.process(open(full, "rb").read(), rel, v), bool(os.stat(full).st_mode & 0o100))
    for rel, full in gen.walk(os.path.join(HERE, "versions", v)):
        files[rel] = (open(full, "rb").read(), bool(os.stat(full).st_mode & 0o100))
    return files


def sync(v, check, adopt):
    tree = os.path.join(ROOT, pp.TREES[v])
    man_path = os.path.join(STATE, v + ".sha256")
    want = wanted(v)
    on_disk = source_files(tree) if os.path.isdir(tree) else set()
    if os.path.exists(man_path):
        man = dict(l.split("  ", 1)[::-1] for l in open(man_path).read().splitlines() if l)
    elif adopt:
        man = {r: sha(os.path.join(tree, r)) for r in on_disk}
    else:
        man = {}
        if on_disk:
            print("%s: %s has files but no record of a sync (first time: --adopt)" % (v, pp.TREES[v]))
            return False
    # 1. edits made by hand in the generated tree
    hand = []
    for rel, h in sorted(man.items()):
        p = os.path.join(tree, rel)
        if not os.path.exists(p):
            hand.append("deleted by hand: " + rel)
        elif sha(p) != h:
            hand.append("edited by hand:  " + rel)
    hand += ["new by hand:     " + r for r in sorted(on_disk - set(man))]
    if hand:
        print("%s: STOP, %s was changed outside the source (move these changes into src/ or versions/%s):"
              % (v, pp.TREES[v], v))
        for x in hand:
            print("    " + x)
        return False
    # 2. what to write and delete
    writes = []
    for rel, (data, ex) in sorted(want.items()):
        p = os.path.join(tree, rel)
        if not os.path.exists(p) or open(p, "rb").read() != data or bool(os.stat(p).st_mode & 0o100) != ex:
            writes.append(rel)
    deletes = sorted(set(man) - set(want))
    if adopt and not os.path.exists(man_path) and (writes or deletes):
        print("%s: --adopt refused, the tree differs from the generated one in %d files" % (v, len(writes) + len(deletes)))
        for x in (writes + deletes)[:20]:
            print("    " + x)
        return False
    print("%s: %d to write, %d to delete%s" % (v, len(writes), len(deletes), " (check only)" if check else ""))
    for x in writes[:30]:
        print("    write  " + x)
    for x in deletes[:30]:
        print("    delete " + x)
    if check:
        return not writes and not deletes
    for rel in writes:
        data, ex = want[rel]
        p = os.path.join(tree, rel)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        tmp = p + ".sync-tmp"
        with open(tmp, "wb") as f:
            f.write(data)
        os.chmod(tmp, 0o755 if ex else 0o644)
        os.replace(tmp, p)
    for rel in deletes:
        p = os.path.join(tree, rel)
        if os.path.exists(p):
            os.remove(p)
    os.makedirs(STATE, exist_ok=True)
    with open(man_path + ".tmp", "w") as f:
        for rel in sorted(want):
            f.write("%s  %s\n" % (hashlib.sha256(want[rel][0]).hexdigest(), rel))
    os.replace(man_path + ".tmp", man_path)
    return True


if __name__ == "__main__":
    args = sys.argv[1:]
    check, adopt = "--check" in args, "--adopt" in args
    vs = [a for a in args if not a.startswith("--")] or pp.VERSIONS
    for v in vs:
        if v not in pp.TREES:
            sys.exit("unknown version %s (versions.txt)" % v)
    ok = all([sync(v, check, adopt) for v in vs])
    sys.exit(0 if ok else 1)
