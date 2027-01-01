#!/usr/bin/env bash
set -euo pipefail

# Bundle official CPython 3.14.0 for Android arm64-v8a (PEP 738) into Day Coder.
# Places executable launcher (libdaypy.so), libpython3.14.so, required shared deps,
# and all non-test lib-dynload native modules inside jniLibs/arm64-v8a/ so Android
# extracts them into nativeLibraryDir (W^X safe, executable on Android 10–16).
# Packs the full Python 3.14 standard library + sitecustomize.py MetaPathFinder
# into assets/python314_stdlib.zip.

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
PY_DIR="$REPO_ROOT/native/daycoder-python"
BUILD_TMP="$(mktemp -d)"
trap 'rm -rf "$BUILD_TMP"' EXIT

PY_VER="3.14.0"
PY_TAR_URL="https://www.python.org/ftp/python/${PY_VER}/python-${PY_VER}-aarch64-linux-android.tar.gz"
PY_TAR="$BUILD_TMP/python-android.tar.gz"

NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_LATEST_HOME:-}}"
if [ -z "$NDK" ] || [ ! -d "$NDK" ]; then
  if [ -d "$ANDROID_HOME/ndk" ]; then
    NDK="$(ls -d "$ANDROID_HOME/ndk/"* | sort -V | tail -n 1)"
  fi
fi
if [ -z "$NDK" ] || [ ! -d "$NDK" ]; then
  echo "ERROR: Android NDK not found" >&2
  exit 1
fi
echo "Using Android NDK: $NDK"

TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64"
CC="$TOOLCHAIN/bin/aarch64-linux-android26-clang"
READELF="$TOOLCHAIN/bin/llvm-readelf"
STRIP="$TOOLCHAIN/bin/llvm-strip"

echo "=== 1. Downloading official CPython ${PY_VER} Android (arm64-v8a) ==="
curl -fsSL --retry 3 "$PY_TAR_URL" -o "$PY_TAR"
mkdir -p "$BUILD_TMP/py"
tar -xzf "$PY_TAR" -C "$BUILD_TMP/py"
PREFIX="$BUILD_TMP/py/prefix"

JNI_OUT="$REPO_ROOT/app/src/main/jniLibs/arm64-v8a"
ASSETS_OUT="$REPO_ROOT/app/src/main/assets"
mkdir -p "$JNI_OUT" "$ASSETS_OUT"

# Clean previous Python libs so rebuilds stay deterministic
rm -f "$JNI_OUT/libdaypy.so" "$JNI_OUT/libpython3.14.so" \
      "$JNI_OUT/libcrypto_python.so" "$JNI_OUT/libssl_python.so" \
      "$JNI_OUT/libsqlite3_python.so" "$JNI_OUT"/libpydyn_*.so

echo "=== 2. Building libdaypy.so launcher (API 26, 16KB page aligned) ==="
"$CC" -O2 -fPIE -pie -Wl,-z,max-page-size=16384 \
  -I"$PREFIX/include/python3.14" \
  -L"$PREFIX/lib" \
  "$PY_DIR/daycoder_python.c" \
  -lpython3.14 -ldl -lm -lc \
  -Wl,-rpath,'$ORIGIN' \
  -o "$JNI_OUT/libdaypy.so"
"$STRIP" "$JNI_OUT/libdaypy.so"
chmod 755 "$JNI_OUT/libdaypy.so"

echo "=== 3. Copying CPython core shared libraries ==="
for lib in libpython3.14.so libcrypto_python.so libssl_python.so libsqlite3_python.so; do
  if [ -f "$PREFIX/lib/$lib" ]; then
    cp "$PREFIX/lib/$lib" "$JNI_OUT/$lib"
    chmod 755 "$JNI_OUT/$lib"
  fi
done

echo "=== 4. Copying all non-test lib-dynload/*.so modules into nativeLibraryDir ==="
DYN_SRC="$PREFIX/lib/python3.14/lib-dynload"
DYN_COUNT=0
for so in "$DYN_SRC"/*.so; do
  [ -f "$so" ] || continue
  base="$(basename "$so")"
  case "$base" in
    _test*|_ctypes_test*|_xxtestfuzz*|xxlimited*|xxsubtype*) continue ;;
  esac
  mod="${base%%.*}"
  cp "$so" "$JNI_OUT/libpydyn_${mod}.so"
  chmod 755 "$JNI_OUT/libpydyn_${mod}.so"
  DYN_COUNT=$((DYN_COUNT + 1))
done
echo "Copied $DYN_COUNT native Python stdlib extension modules."

echo "=== 5. Checking NEEDED shared libs for Android compatibility ==="
"$READELF" -d "$JNI_OUT/libpython3.14.so" | grep NEEDED || true
"$READELF" -d "$JNI_OUT/libdaypy.so" | grep NEEDED || true

echo "=== 6. Packing full Python ${PY_VER} standard library + sitecustomize.py ==="
# Note: keep empty lib-dynload dir; real *.so modules live in jniLibs/arm64-v8a/libpydyn_*.so
STAGE="$BUILD_TMP/stdlib_stage"
mkdir -p "$STAGE/lib/python3.14" "$STAGE/lib/python3.14/lib-dynload"

python3 - "$PREFIX/lib/python3.14" "$STAGE/lib/python3.14" "$PY_VER" <<'PYEOF'
import os, shutil, sys

src, dst, py_ver = sys.argv[1], sys.argv[2], sys.argv[3]
SKIP_TOP = {
    "test", "tests", "idlelib", "tkinter", "turtledemo",
    "ensurepip", "pydoc_data", "lib2to3", "lib-dynload", "__pycache__",
    "config-3.14-aarch64-linux-android"
}

copied = 0
for entry in os.listdir(src):
    if entry in SKIP_TOP:
        continue
    s_path = os.path.join(src, entry)
    d_path = os.path.join(dst, entry)
    if os.path.isdir(s_path):
        shutil.copytree(
            s_path, d_path,
            ignore=shutil.ignore_patterns("__pycache__", "*.pyc", "*.pyo", "test", "tests")
        )
        for _, _, files in os.walk(d_path):
            copied += len(files)
    elif entry.endswith(".py"):
        shutil.copy2(s_path, d_path)
        copied += 1

# Also copy _sysconfigdata if located directly in prefix/lib/
parent_lib = os.path.dirname(src)
for entry in os.listdir(parent_lib):
    if entry.startswith("_sysconfigdata") and entry.endswith(".py"):
        shutil.copy2(os.path.join(parent_lib, entry), os.path.join(dst, entry))
        copied += 1

print(f"Staged {copied} Python {py_ver} stdlib files.")

# Write sitecustomize.py so native extensions load safely from Android nativeLibraryDir
site_custom = '''"""Day Coder Android CPython native-extension loader (W^X safe)."""
import importlib.abc
import importlib.machinery
import importlib.util
import os
import sys

_NATIVE_DIR = os.environ.get("DAYPY_NATIVELIB", "")


class _DayCoderDynloadFinder(importlib.abc.MetaPathFinder):
    def find_spec(self, fullname, path, target=None):
        if "." in fullname or not _NATIVE_DIR:
            return None
        candidate = os.path.join(_NATIVE_DIR, f"libpydyn_{fullname}.so")
        if os.path.isfile(candidate):
            loader = importlib.machinery.ExtensionFileLoader(fullname, candidate)
            return importlib.util.spec_from_file_location(fullname, candidate, loader=loader)
        return None


if _NATIVE_DIR and os.path.isdir(_NATIVE_DIR):
    # Insert AFTER BuiltinImporter/FrozenImporter so built-ins win, BEFORE PathFinder
    _insert_at = 2 if len(sys.meta_path) >= 2 else 0
    sys.meta_path.insert(_insert_at, _DayCoderDynloadFinder())

# Safety guard: if CPython 3.14's _android_support ever wrapped stdout/stderr in TextLogStream,
# restore direct unbuffered fd 1 / fd 2 so Day Coder's unified terminal receives all output.
if type(sys.stdout).__name__ == "TextLogStream":
    sys.stdout = open(1, "w", encoding="utf-8", errors="backslashreplace", buffering=1, closefd=False)
if type(sys.stderr).__name__ == "TextLogStream":
    sys.stderr = open(2, "w", encoding="utf-8", errors="backslashreplace", buffering=1, closefd=False)
'''
with open(os.path.join(dst, "sitecustomize.py"), "w", encoding="utf-8") as f:
    f.write(site_custom)

# Bundle manifest marker for upgrade verification
with open(os.path.join(os.path.dirname(os.path.dirname(dst)), "BUNDLE_VERSION"), "w", encoding="utf-8") as f:
    f.write(f"cpython-{py_ver}-arm64-v8a-v2\n")
PYEOF

rm -f "$ASSETS_OUT/python314_stdlib.zip"
(cd "$STAGE" && zip -9 -r -q "$ASSETS_OUT/python314_stdlib.zip" BUNDLE_VERSION lib)

ls -lh "$JNI_OUT/libdaypy.so" "$JNI_OUT/libpython3.14.so" "$ASSETS_OUT/python314_stdlib.zip"
echo "Total arm64-v8a Python jniLibs size:"
du -sh "$JNI_OUT"
