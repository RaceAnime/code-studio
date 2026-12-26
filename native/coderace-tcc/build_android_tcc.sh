#!/usr/bin/env bash
set -euo pipefail

# Build Code Race's offline C compiler (libtcc.so + full Bionic C headers) for arm64-v8a
# Runs inside GitHub Actions CI (ubuntu-latest) with Android NDK installed.

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
NATIVE_DIR="$REPO_ROOT/native/coderace-tcc"
BUILD_TMP="$(mktemp -d)"
trap 'rm -rf "$BUILD_TMP"' EXIT

# Locate Android NDK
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
AR="$TOOLCHAIN/bin/llvm-ar"
STRIP="$TOOLCHAIN/bin/llvm-strip"
SYSROOT="$TOOLCHAIN/sysroot"

echo "=== 1. Cloning TinyCC (mob branch) ==="
git clone --depth 1 --branch mob https://github.com/TinyCC/tinycc.git "$BUILD_TMP/tinycc"
cd "$BUILD_TMP/tinycc"

echo "=== 2. Patching tccrun.c for Android Scudo-safe W^X ==="
python3 "$NATIVE_DIR/patch_tccrun.py" "$BUILD_TMP/tinycc/tccrun.c"

echo "=== 3. Building host cross-tcc (x86_64 -> aarch64) for CI header verification ==="
HOST_OUT="$BUILD_TMP/host-tcc"
mkdir -p "$HOST_OUT"
./configure --prefix="$HOST_OUT" --cpu=x86_64 --enable-cross --disable-static
make -j"$(nproc)" aarch64-tcc
cp aarch64-tcc "$BUILD_TMP/aarch64-tcc-check"
make clean || true

echo "=== 4. Building arm64-v8a libtcc.a + libtcc.so (Android API 26, 16KB page aligned) ==="
TCC_CFLAGS="-O2 -fPIE -fPIC -D__ANDROID__ -D__ANDROID_API__=26 -DCONFIG_RUNMEM_RO=1 -DCONFIG_TCC_STATIC=0 -DTCC_TARGET_ARM64 -DCONFIG_TCC_BCHECK=0 -DCONFIG_TCC_BACKTRACE=0 -DCONFIG_TCCDIR=\"/data/local/tmp/tcc\" -Wno-unused-result -Wno-pointer-sign"
TCC_LDFLAGS="-fPIE -pie -Wl,-z,max-page-size=16384 -Wl,--no-as-needed -ldl -lm -lc -lpthread"

# Generate config.h for arm64 target
cat > config.h <<'EOF'
#define TCC_VERSION "0.9.28rc"
#define GCC_MAJOR 0
#define GCC_MINOR 0
#define CONFIG_TCCDIR "/data/local/tmp/tcc"
#define CONFIG_TCC_CRTPREFIX "/system/lib64"
#define CONFIG_TCC_SYSINCLUDEPATHS "{B}/include:{B}/../include:{B}/../include/aarch64-linux-android"
#define CONFIG_TCC_LIBPATHS "{B}:/system/lib64"
#define CONFIG_TCC_ELFINTERP "/system/bin/linker64"
#define CONFIG_RUNMEM_RO 1
#define CONFIG_TCC_BCHECK 0
#define CONFIG_TCC_BACKTRACE 0
EOF

# Compile libtcc core (native ARM64 target)
"$CC" $TCC_CFLAGS -DLIBTCC_AS_DLL=0 -c libtcc.c -o "$BUILD_TMP/libtcc.o"
"$AR" rcs "$BUILD_TMP/libtcc.a" "$BUILD_TMP/libtcc.o"

# Build Code Race launcher binary named libtcc.so (so Android extracts it executable in nativeLibraryDir)
"$CC" $TCC_CFLAGS -I"$BUILD_TMP/tinycc" \
  "$NATIVE_DIR/coderace_tcc.c" "$BUILD_TMP/libtcc.a" \
  -o "$BUILD_TMP/libtcc.so" $TCC_LDFLAGS
"$STRIP" "$BUILD_TMP/libtcc.so"

# Build libtcc1.a (TinyCC ARM64 runtime support helpers; runmain.o lives standalone in sysroot/tcc)
mkdir -p "$BUILD_TMP/tcc_rt"
RT_OBJS=""
for f in lib/libtcc1.c lib/lib-arm64.c lib/dsohandle.c lib/va_list.c; do
  if [ -f "$f" ]; then
    base="$(basename "$f" | sed 's/\.[^.]*$//')"
    "$CC" -O2 -fPIC -c "$f" -o "$BUILD_TMP/tcc_rt/${base}.o" && RT_OBJS="$RT_OBJS $BUILD_TMP/tcc_rt/${base}.o"
  fi
done
if [ -n "$RT_OBJS" ]; then
  "$AR" rcs "$BUILD_TMP/libtcc1.a" $RT_OBJS
fi

echo "=== 5. Assembling full Bionic C stdlib sysroot zip ==="
STAGE="$BUILD_TMP/sysroot"
mkdir -p "$STAGE/tcc/include" "$STAGE/include"

# Copy TCC compiler built-in headers (stdarg.h, stddef.h, float.h, stdbool.h, etc.)
cp -r "$BUILD_TMP/tinycc/include/"* "$STAGE/tcc/include/"
cp "$NATIVE_DIR/coderace_compat.h" "$STAGE/tcc/coderace_compat.h"
if [ -f "$BUILD_TMP/libtcc1.a" ]; then
  cp "$BUILD_TMP/libtcc1.a" "$STAGE/tcc/libtcc1.a"
fi
# Build runmain.o directly inside sysroot/tcc because tcc_run() loads it via tcc_add_support(s1, "runmain.o")
"$CC" -O2 -fPIC -c "$BUILD_TMP/tinycc/lib/runmain.c" -o "$STAGE/tcc/runmain.o"

# Copy FULL Android NDK Bionic C standard & POSIX headers (skipping huge non-C dirs like c++, vulkan, GL, etc.)
python3 - <<PYEOF
import os, shutil

src = r"$SYSROOT/usr/include"
dst = r"$STAGE/include"

SKIP_TOP_DIRS = {
    "c++", "vulkan", "vk_video", "GLES", "GLES2", "GLES3", "EGL", "KHR",
    "SLES", "OMXAL", "aaudio", "amidi", "android", "camera", "drm",
    "jnigraphics", "media", "neuralnetworks", "native_window", "hwc",
    "sync", "sound", "video", "xen", "rdma", "drm", "mtd", "scsi",
    "i686-linux-android", "x86_64-linux-android", "arm-linux-androideabi",
    "riscv64-linux-android"
}

copied = 0
for entry in os.listdir(src):
    if entry in SKIP_TOP_DIRS:
        continue
    s_path = os.path.join(src, entry)
    d_path = os.path.join(dst, entry)
    if os.path.isdir(s_path):
        shutil.copytree(s_path, d_path, dirs_exist_ok=True)
        for _, _, files in os.walk(d_path):
            copied += len(files)
    else:
        shutil.copy2(s_path, d_path)
        copied += 1
print(f"Copied {copied} Bionic C/POSIX header files into sysroot.")
PYEOF

echo "=== 6. Smoke-testing Bionic C headers with aarch64 cross-TCC ==="
cat > "$BUILD_TMP/test_all_libs.c" <<'EOF'
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include <math.h>
#include <ctype.h>
#include <limits.h>
#include <float.h>
#include <stdint.h>
#include <inttypes.h>
#include <stdbool.h>
#include <stddef.h>
#include <stdarg.h>
#include <time.h>
#include <errno.h>
#include <assert.h>
#include <signal.h>
#include <setjmp.h>
#include <locale.h>
#include <unistd.h>
#include <fcntl.h>
#include <dirent.h>
#include <pthread.h>
#include <sys/types.h>
#include <sys/stat.h>
#include <sys/time.h>
#include <regex.h>
#include <getopt.h>
#include <search.h>
#include <alloca.h>

typedef struct { int x; int y; } Point;

static int cmp_int(const void *a, const void *b) {
    return (*(const int *)a - *(const int *)b);
}

int main(void) {
    int n = 0;
    scanf("%d", &n);
    int *arr = (int *)malloc(sizeof(int) * 4);
    arr[0] = 9; arr[1] = 3; arr[2] = 7; arr[3] = 1;
    qsort(arr, 4, sizeof(int), cmp_int);
    char buf[64];
    strcpy(buf, "hello");
    double r = sqrt(16.0) + sin(0.0) + pow(2.0, 3.0);
    Point p = { arr[0], toupper('a') };
    printf("%s %d %.1f %d %d\n", buf, (int)strlen(buf), r, p.x, isdigit('5'));
    free(arr);
    return 0;
}
EOF

"$BUILD_TMP/aarch64-tcc-check" \
  -B"$STAGE/tcc" \
  -I"$STAGE/tcc/include" \
  -I"$STAGE/include" \
  -I"$STAGE/include/aarch64-linux-android" \
  -D__ANDROID__=1 -D__ANDROID_API__=26 -D_GNU_SOURCE=1 -D__BIONIC__=1 -D__LP64__=1 -D__aarch64__=1 \
  -U_FORTIFY_SOURCE \
  -include "$STAGE/tcc/coderace_compat.h" \
  -c "$BUILD_TMP/test_all_libs.c" -o "$BUILD_TMP/test_all_libs.o"
echo "SUCCESS: ALL 29 C/POSIX headers parsed and compiled cleanly with aarch64-tcc!"

echo "=== 7. Copying artifacts into Android project ==="
mkdir -p "$REPO_ROOT/app/src/main/jniLibs/arm64-v8a" "$REPO_ROOT/app/src/main/assets"
cp "$BUILD_TMP/libtcc.so" "$REPO_ROOT/app/src/main/jniLibs/arm64-v8a/libtcc.so"
chmod 755 "$REPO_ROOT/app/src/main/jniLibs/arm64-v8a/libtcc.so"

rm -f "$REPO_ROOT/app/src/main/assets/tcc_sysroot.zip"
(cd "$STAGE" && zip -9 -r -q "$REPO_ROOT/app/src/main/assets/tcc_sysroot.zip" .)

ls -lh "$REPO_ROOT/app/src/main/jniLibs/arm64-v8a/libtcc.so" "$REPO_ROOT/app/src/main/assets/tcc_sysroot.zip"
