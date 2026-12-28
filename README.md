<p align="center">
  <img src="assets/app-icon.png" width="96" alt="Day Coder icon" />
</p>

<h1 align="center">Day Coder</h1>

<p align="center">
  <strong>Independent Dual-Mode Android IDE &amp; Interactive Code Runner</strong><br/>
  Smart auto-indent &amp; bracket pairing · Enhanced syntax highlighting · Offline native ARM64 TinyCC · Online GCC / OpenJDK / Python / Go / Rust · Unified interactive terminal
</p>

<p align="center">
  <a href="https://github.com/RaceAnime/day-coder/releases/latest">
    <img src="https://img.shields.io/github/v/release/RaceAnime/day-coder?color=6366F1&label=Release&style=flat-square" alt="Latest Release" />
  </a>
  <a href="https://github.com/RaceAnime/day-coder/actions/workflows/build.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/RaceAnime/day-coder/build.yml?branch=main&color=10B981&label=Build&style=flat-square" alt="Build Status" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(arm64)-0F172A?style=flat-square&logo=android&logoColor=818CF8" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Offline-TinyCC%20ARM64-10B981?style=flat-square" alt="Offline TinyCC ARM64" />
</p>

---

## Download &amp; Install

### Android (`arm64-v8a`, Android 8.0+)
1. Open the [**Latest Release (`v3.1.2`)**](https://github.com/RaceAnime/day-coder/releases/latest).
2. Download **`CodeStudio-release.apk`** and install (`com.codestudio.app`).
3. *(Optional)* Verify integrity against **`SHA256SUMS`** attached to the release.

### Windows PC (`AMD64 / x64`, Windows 10/11) — **Zero Setup!**
1. Open the [**Windows Desktop Release (`v4.1.0-desktop`)**](https://github.com/RaceAnime/day-coder/releases/tag/v4.1.0-desktop).
2. Download either:
   - **`DayCoder-x64.msi`** — full Windows Installer (adds Start Menu &amp; Desktop shortcuts + clean uninstall).
   - **`DayCoder-Desktop-x64.zip`** — portable build (extract anywhere and run `DayCoder.exe`).
3. **Nothing to install or add to PATH** — ships with:
   - **Smart Code Editor (`CodeMirror 5`)** with syntax highlighting, auto-indent, `{|}` block expansion, bracket matching &amp; auto-closing, Find/Replace, comment toggle, multi-tabs, and file explorer.
   - **Unified Interactive Terminal (`xterm.js 5.5`)** — output and live `stdin` typing happen in **one single terminal panel** (no separate input bar!).
   - **Bundled 100% Offline Runtimes:** **Full C &amp; C++ (`w64devkit` GCC/G++ C17/C++20 STL + `-static`)**, **Python 3.12 (`embed amd64`)**, **JavaScript (`Node.js` built-in)**, **SQL (`SQLite 3 win64`)**, **Live HTML/CSS/JS Preview**, and **JSON Validator**.
   - **Online Compiler Fallback (Wandbox HTTPS):** **Java**, **Go**, **Rust**, **TypeScript**, and **Bash** work immediately out of the box (or locally if installed).

---

## Key Features

- **Smart Code Editor:**
  - Smart **auto-indentation on Enter** (expands `{|}`, `(|)`, `[|]` blocks cleanly, auto-indents after `{` / `:`, auto-dedents closing `}`, `)`, `]`).
  - **Auto-closing brackets &amp; quotes**, over-type skip, and empty-pair Backspace delete.
  - Upgraded **dark syntax highlighter** (keywords, types, function calls, Python triple-quoted &amp; f/r-strings, C/C++ `#include <header>` directives, full HTML tag/attribute/value coloring, comments, numbers, matching bracket pair highlights, and active-line highlight).
  - Open **file tabs bar**, auto-width **line number gutter** with active-line highlight, **Undo/Redo**, **Indent/Outdent**, **Comment Toggle**, **Format/Auto-Indent**, **Find &amp; Replace**, **Word Wrap toggle**, and **Ln/Col status bar**.
  - **Tablet Hardware Keyboard Support:** Arrow keys &amp; `Tab`/`Shift+Tab` stay trapped inside the editor (no accidental focus jumps!), plus keyboard shortcuts (`Ctrl+Z`/`Y`, `Ctrl+/`, `Ctrl+F`, `Ctrl+S`, `Ctrl+]`/`[`, `Ctrl+Enter`/`F5` to run, `Shift+Alt+F` to format, `Esc`).
- **Offline Native C Compiler (`TinyCC / libtcc.so`):** Compiles and executes real ARM64 C code directly on-device with **1,189 bundled Android NDK Bionic C/POSIX headers** — full `stdio.h`, `stdlib.h`, `string.h`, `math.h`, `ctype.h`, `limits.h`, and more with zero internet connection.
- **Dual-Mode Execution (12 Languages):** Run **Offline** interactively on your device or switch to **Online native compilers** (GCC 13, G++, OpenJDK 21, CPython 3.13, Go, Rust via Wandbox) when you want full desktop standard libraries.
- **Unified Interactive Terminal:** Output and live `stdin` input live inside **one single terminal panel** — handles multiple sequential `scanf`, `cin`, `Scanner`, and `input()` prompts naturally without juggling separate tabs.
- **Developer Comforts:** Dark/Light mode toggle, adjustable editor font size, syntax-friendly monospace editor, quick sample templates, **Open GitHub Repository**, and in-app **Check for Updates**.

---

## Tech Stack

| Component | Technology |
| :--- | :--- |
| Language &amp; UI | Kotlin, Jetpack Compose, Material 3 |
| Offline C Engine | Embedded ARM64 TinyCC (`libtcc.so`) + Bionic NDK Headers |
| Online Compilers | Wandbox API (GCC 13, G++, OpenJDK 21, CPython 3.13, Go, Rust) |
| Build &amp; CI | Gradle, Android NDK, GitHub Actions |

## Building from Source

```bash
git clone https://github.com/RaceAnime/day-coder.git
cd day-coder
gradle assembleRelease
```

Optional GitHub Actions signing secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

---

## More Great Love Sovereign Projects

- **[Day VBrowser](https://github.com/RaceAnime/day-vbrowser)** — GeckoView browser with built-in WireGuard, OpenVPN &amp; VPNGate
- **[Day Browser](https://github.com/RaceAnime/day-browser)** — Clean, VPN-free Royal Gold GeckoView browser
- **[Dayscanner](https://github.com/RaceAnime/dayscanner)** — 100% offline glassmorphic document scanner &amp; PDF suite
- **[DwnRace](https://github.com/RaceAnime/dwnrace)** — Light cyan browser &amp; media downloader

<p align="center">
  <img src="assets/sovereign-symbol.png" width="32" alt="Great Love Sovereign" /><br/>
  <sub>Made with 💕 by <strong>Great Love Sovereign</strong></sub>
</p>
