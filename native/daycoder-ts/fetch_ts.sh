#!/usr/bin/env bash
set -euo pipefail

# Download official TypeScript 5.6.2 transpiler (Apache 2.0) and gzip it for
# 100% offline TypeScript execution inside Day Coder's sandboxed WebView.

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ASSETS_OUT="$REPO_ROOT/app/src/main/assets"
BUILD_TMP="$(mktemp -d)"
trap 'rm -rf "$BUILD_TMP"' EXIT

mkdir -p "$ASSETS_OUT"
TS_VER="5.6.2"
TS_URL="https://registry.npmjs.org/typescript/-/typescript-${TS_VER}.tgz"

echo "=== Downloading TypeScript ${TS_VER} (lib/typescript.js) ==="
curl -fsSL --retry 3 "$TS_URL" -o "$BUILD_TMP/ts.tgz"
tar -xzf "$BUILD_TMP/ts.tgz" -C "$BUILD_TMP" package/lib/typescript.js
# Store raw .js — Android aapt2 automatically deflates it to ~1.6 MB inside the APK and keeps exact asset name
cp "$BUILD_TMP/package/lib/typescript.js" "$ASSETS_OUT/typescript.js"
ls -lh "$ASSETS_OUT/typescript.js"
