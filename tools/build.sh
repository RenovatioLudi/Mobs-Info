#!/usr/bin/env bash
# tools/build.sh <mc>|all : generate each version's tree from src/ + versions/ (tools/sync.py), build it with Gradle,
# and print one line per version: "BUILD <mc>: OK" or "BUILD <mc>: FAILED" followed by the compiler errors.
# "all" builds every version in versions.txt in parallel. Logs go to /tmp/<modid>-build/<mc>.log.
#
# On success the dev jars are copied to dist/dev/<modid>-DEV-<mc>-<loader>.jar (override the folder with QOL_DEV_DIR).
# --driver (after the version) also builds the test driver jars.
# Those are the jars to drop into a test instance; the release jars stay in Versions/<mc>/<loader>/build/libs.
#
# The optional NEI dependency is read from ../NEI port/dist/dev by default; set NEI_DEV_DIR (or -Pnei_dev_dir) to
# point somewhere else. Gradle runs --offline: run one build without it first on a fresh machine.
set -u
ROOT=$(cd "$(dirname "$0")/.." && pwd)
MODID=$(sed -n 's/^mod_id *= *//p' "$ROOT/src/gradle.properties" | tr -d '[:space:]')
LOGS=/tmp/$MODID-build
DEV=${QOL_DEV_DIR:-$ROOT/dist/dev}
VERSIONS_FILE=$ROOT/versions.txt
mkdir -p "$LOGS" "$DEV"

dir_of() { awk -v v="$1" '$1==v {print $2}' "$VERSIONS_FILE"; }
all_versions() { awk '!/^#/ && NF {print $1}' "$VERSIONS_FILE"; }
tasks_of() {
  if [ "$1" = 1.20.1 ]; then echo ":forge:build :fabric:build"; else echo ":neoforge:build :fabric:build"; fi
  # --driver: also the test driver's jars. They stay in Versions/<mc>/<loader>/build/libs/<modid>-smoketest-*.jar
  # and never go to dist/dev. A mod without a driver (src/*/src/smoketest) has none to build.
  if [ "${DRIVER:-0}" = 1 ] && ls "$ROOT"/src/*/src/smoketest >/dev/null 2>&1; then
    case "$1" in
      1.20.1) echo ":forge:reobfSmoketestJar :fabric:remapSmoketestJar" ;;
      1.21.1) echo ":neoforge:smoketestJar :fabric:remapSmoketestJar" ;;
      *) echo ":neoforge:smoketestJar :fabric:smoketestJar" ;;
    esac
  fi
}
loaders_of() { if [ "$1" = 1.20.1 ]; then echo "forge fabric"; else echo "neoforge fabric"; fi; }

DRIVER=0
if [ $# -eq 2 ] && [ "$2" = --driver ]; then DRIVER=1; set -- "$1"; fi
if [ $# -ne 1 ]; then echo "usage: tools/build.sh <mc>|all [--driver]" >&2; exit 2; fi
if [ "$1" = all ]; then TREES=$(all_versions); else
  [ -n "$(dir_of "$1")" ] || { echo "unknown version $1 (see versions.txt)" >&2; exit 2; }
  TREES=$1
fi

ver() { sed -n 's/^mod_version *= *//p' "$1/gradle.properties" | tr -d '[:space:]'; }

publish_dev() {  # $1 tree, $2 dir
  local tree=$1 dir=$2 v l jar
  v=$(ver "$dir")
  for l in $(loaders_of "$tree"); do
    jar=$dir/$l/build/libs/$MODID-$l-$tree-$v.jar
    if [ -f "$jar" ]; then
      ( flock 9; cp -f "$jar" "$DEV/$MODID-DEV-$tree-$l.jar" ) 9>"$DEV/.lock"
    else
      echo "missing $jar" >>"$LOGS/$tree.log"; return 1
    fi
  done
}

build_one() {  # $1 tree; writes $LOGS/<tree>.log and $LOGS/<tree>.rc
  local tree=$1 dir rc
  dir=$ROOT/$(dir_of "$tree")
  : >"$LOGS/$tree.log"
  if ! python3 "$ROOT/tools/sync.py" "$tree" >>"$LOGS/$tree.log" 2>&1; then echo SYNC >"$LOGS/$tree.rc"; return; fi
  ( cd "$dir" && ./gradlew --offline $(tasks_of "$tree") ) >>"$LOGS/$tree.log" 2>&1
  rc=$?
  if [ $rc -eq 0 ]; then publish_dev "$tree" "$dir" || rc=1; fi
  echo $rc >"$LOGS/$tree.rc"
}

summary() {  # $1 tree
  local tree=$1 rc
  rc=$(cat "$LOGS/$tree.rc" 2>/dev/null || echo 1)
  if [ "$rc" = 0 ]; then echo "BUILD $tree: OK"; return 0; fi
  if [ "$rc" = SYNC ]; then echo "BUILD $tree: SYNC FAILED"; tail -n 20 "$LOGS/$tree.log"; return 1; fi
  echo "BUILD $tree: FAILED (log: $LOGS/$tree.log)"
  grep -E '(error:|\.java:[0-9]+:|FAILURE:|What went wrong|^> |Could not|missing )' "$LOGS/$tree.log" | head -n 40
  return 1
}

for t in $TREES; do build_one "$t" & done
wait
RC=0
for t in $TREES; do summary "$t" || RC=1; done
exit $RC
