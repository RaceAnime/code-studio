#!/bin/bash
# Cross-compile Day Coder Desktop for Windows x64 (AMD64)
# Produces:
#   build/DayCoder-x64.exe  (standalone portable executable)
#   build/DayCoder-x64.msi  (Windows Installer package with Start Menu & Desktop shortcuts)
set -euo pipefail
D=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$D/build"

if command -v x86_64-w64-mingw32-clang++ >/dev/null 2>&1; then
  CC="x86_64-w64-mingw32-clang++"
  RC="x86_64-w64-mingw32-windres"
  SYSROOT_FLAGS=()
  RC_FLAGS=()
else
  SYSROOT=${MINGW_X64_SYSROOT:-/tmp/lmx64}
  RESDIR=$(ls -d "$SYSROOT"/lib/clang/* | head -1)
  CC="/usr/lib/llvm-mingw/bin/clang++"
  RC="/usr/lib/llvm-mingw/bin/llvm-windres"
  SYSROOT_FLAGS=(--target=x86_64-w64-mingw32 --sysroot="$SYSROOT"
    -resource-dir="$RESDIR" -fuse-ld=lld -rtlib=compiler-rt -stdlib=libc++
    -unwindlib=libunwind -L"$SYSROOT/x86_64-w64-mingw32/lib")
  RC_FLAGS=(--target=pe-x86-64 -I"$SYSROOT/generic-w64-mingw32/include" -I"$SYSROOT/x86_64-w64-mingw32/include")
fi

echo "1/3 Compiling Win32 resources (icon + manifest + version info)..."
(cd "$D" && "$RC" "${RC_FLAGS[@]}" -i daycoder.rc -o build/daycoder.res -O coff)

echo "2/3 Cross-compiling DayCoder-x64.exe (AMD64/x64, static C++ runtime, zero extra DLLs)..."
"$CC" "${SYSROOT_FLAGS[@]}" -std=c++17 -O2 -municode -mwindows -static -s \
  -D_WIN32_WINNT=0x0A00 -DWINVER=0x0A00 \
  "$D/src/main.cpp" "$D/build/daycoder.res" \
  -o "$D/build/DayCoder-x64.exe" \
  -luser32 -lgdi32 -lcomctl32 -lcomdlg32 -lshell32 -lwinhttp -ldwmapi -lole32 \
  -lc++ -lunwind -lwinpthread

ls -lh "$D/build/DayCoder-x64.exe"
file "$D/build/DayCoder-x64.exe" || true

if command -v wixl >/dev/null 2>&1; then
  echo "3/3 Building DayCoder-x64.msi installer with wixl..."
  (cd "$D" && wixl -a x64 -o "$D/build/DayCoder-x64.msi" "$D/daycoder.wxs")
  ls -lh "$D/build/DayCoder-x64.msi"
else
  echo "3/3 Skipping .msi (wixl not installed)"
fi

echo "Done! Outputs in $D/build/"
