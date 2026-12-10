#!/usr/bin/env bash
# Rebuild the sandbox-only Android gate environment using ONLY the hosts this sandbox may reach:
# pypi.org (jdk4py Java 17 runtime), api.github.com (ECJ 3.45.0 jar via the blob API) and github.com
# (the pinned Telegram tree). Deliberately NOT the full Gradle/SDK toolchain in setup_build_env.sh,
# which needs api.adoptium.net and dl.google.com — both blocked here. Enough to run
# perf_audit_check.sh and run_phase18_tests.sh (source audits + JVM verification suites) locally;
# the APK gates (Javac/R8/apkcheck) still belong to CI.
set -uo pipefail
PROJ=${IOSGRAM_PROJECT_DIR:-/home/user/iosgram-33e-recovery}
ENVDIR=${IOSGRAM_BUILD_ENV_DIR:-$HOME/.cache/buildenv}
REPO=${IOSGRAM_ANDROID_DIR:-$HOME/.cache/repos/android}
BASE_SHA=378037ad3c81fe838d8e16fbf3af0b4b58e9f0df
mkdir -p "$ENVDIR/bin" "$ENVDIR/platforms/android-36" "$(dirname "$REPO")"
log() { echo "[$(date +%H:%M:%S)] $*"; }

# 1. Java 17 runtime from PyPI (jdk4py ships a full JRE/JDK image).
if [ ! -x "$ENVDIR/bin/java" ]; then
  log "installing jdk4py (Java 17) from pypi"
  PY="$ENVDIR/venv/bin/python"
  if [ ! -x "$PY" ]; then
    python3 -m venv "$ENVDIR/venv" >/dev/null 2>&1 || true
  fi
  if [ -x "$PY" ]; then
    "$PY" -m pip install --quiet --disable-pip-version-check jdk4py==17.0.9.2 \
      || "$PY" -m pip install --quiet --disable-pip-version-check --index-url https://pypi.org/simple jdk4py==17.0.9.2
  else
    # No venv module available: install into the user site instead.
    PY=python3
    python3 -m pip install --quiet --disable-pip-version-check --break-system-packages --user jdk4py==17.0.9.2
  fi
  JDKDIR=$("$PY" -c 'import jdk4py,os;print(os.path.join(os.path.dirname(jdk4py.__file__),"jdk"))' 2>/dev/null)
  if [ -z "$JDKDIR" ] || [ ! -d "$JDKDIR" ]; then
    JDKDIR=$(dirname "$(dirname "$(find "$HOME" -type f -path "*jdk*/bin/java" 2>/dev/null | head -1)")")
  fi
  [ -x "$JDKDIR/bin/java" ] || { log "no java runtime found (JDKDIR=$JDKDIR)"; exit 1; }
  cat > "$ENVDIR/bin/java" <<E3
#!/usr/bin/env bash
exec $JDKDIR/bin/java "\$@"
E3
  chmod +x "$ENVDIR/bin/java"
  log "java -> $("$ENVDIR/bin/java" -version 2>&1 | head -1)"
fi

# 2. Eclipse JDT batch compiler 3.45.0 (javac stand-in; tolerates the unresolved Android symbols).
#    Maven Central is outside this sandbox's allow-list, so the jar is pulled through the GitHub blob API
#    from a Maven-layout mirror repo; raw.githubusercontent.com itself is not reachable.
if [ ! -s "$ENVDIR/ecj.jar" ]; then
  log "fetching Eclipse JDT compiler 3.45.0 through the GitHub blob API"
  BLOB=$(gh api "repos/NorbertXYZ/eclipse-maven/contents/org/eclipse/jdt/ecj/3.45.0" \
    --jq '.[] | select(.name=="ecj-3.45.0.jar") | .sha' 2>/dev/null | head -1)
  if [ -n "$BLOB" ]; then
    gh api -H "Accept: application/vnd.github.raw" "repos/NorbertXYZ/eclipse-maven/git/blobs/$BLOB" > "$ENVDIR/ecj.jar" 2>/dev/null
  fi
  [ -s "$ENVDIR/ecj.jar" ] || { log "ecj fetch failed"; rm -f "$ENVDIR/ecj.jar"; exit 1; }
  log "ecj -> $("$ENVDIR/bin/java" -cp "$ENVDIR/ecj.jar" org.eclipse.jdt.internal.compiler.batch.Main -version 2>&1 | head -1)"
fi
cat > "$ENVDIR/bin/javac" <<E4
#!/usr/bin/env bash
exec $ENVDIR/bin/java -Xmx1536m -cp $ENVDIR/ecj.jar org.eclipse.jdt.internal.compiler.batch.Main -17 -nowarn "\$@"
E4
chmod +x "$ENVDIR/bin/javac"
log "javac -> $("$ENVDIR/bin/javac" -version 2>&1 | head -1)"

# 3. android.jar (optional: only the Javac compile smoke-test needs it, the source gates do not).
if [ ! -f "$ENVDIR/android-sdk/platforms/android-36/android.jar" ]; then
  log "android.jar not present; source gates do not require it"
fi

# 4. The patched Telegram tree the gates audit.
if [ ! -d "$REPO/.git" ] || [ ! -f "$REPO/gradle.properties" ]; then
  log "cloning Telegram $BASE_SHA (depth 1)"
  rm -rf "$REPO"; mkdir -p "$REPO"
  git -C "$REPO" init -q . || exit 1
  git -C "$REPO" remote add origin https://github.com/DrKLO/Telegram.git
  git -C "$REPO" fetch -q --depth 1 origin "$BASE_SHA" || exit 1
  git -C "$REPO" checkout -q --detach FETCH_HEAD || exit 1
  log "applying overlay (patches + files)"
  IOSGRAM_PROJECT_DIR="$PROJ" IOSGRAM_ANDROID_DIR="$REPO" IOSGRAM_OVERLAY_DIR="$PROJ/overlay" \
    bash "$PROJ/tools/apply_overlay.sh" || exit 1
fi
log "tree head: $(grep -m1 APP_VERSION_CODE "$REPO/gradle.properties")"
log "LOCAL GATES ENV READY"
