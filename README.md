<p align="center">
  <img src="assets/sovereign-symbol.png" width="88" alt="Great Love Sovereign" />
</p>

<h1 align="center">Code Race</h1>

<p align="center">
  <strong>Fast Dual-Mode Android IDE &amp; Interactive Code Runner</strong><br/>
  Offline native ARM64 TinyCC + 1,189 Bionic C/POSIX headers · Online GCC / OpenJDK / Python / Go / Rust · VS Code-style terminal
</p>

<p align="center">
  <a href="https://github.com/RaceAnime/code-studio/releases/latest">
    <img src="https://img.shields.io/github/v/release/RaceAnime/code-studio?color=6366F1&label=Release&style=flat-square" alt="Latest Release" />
  </a>
  <a href="https://github.com/RaceAnime/code-studio/actions/workflows/build.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/RaceAnime/code-studio/build.yml?branch=main&color=10B981&label=Build&style=flat-square" alt="Build Status" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(arm64)-0F172A?style=flat-square&logo=android&logoColor=818CF8" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Offline-TinyCC%20ARM64-10B981?style=flat-square" alt="Offline TinyCC ARM64" />
</p>

---

## Download &amp; Install

1. Open the [**Latest Release (`v3.0.2`)**](https://github.com/RaceAnime/code-studio/releases/latest).
2. Download **`CodeStudio-release.apk`** (`arm64-v8a`, Android 8.0 / API 26+).
3. Open the APK to install (`com.codestudio.app`).
4. *(Optional)* Verify integrity against **`SHA256SUMS`** attached to the release.

---

## Key Features

- **Offline Native C Compiler (`TinyCC / libtcc.so`):** Compiles and executes real ARM64 C code directly on-device with **1,189 bundled Android NDK Bionic C/POSIX headers** — full `stdio.h`, `stdlib.h`, `string.h`, `math.h`, `ctype.h`, `limits.h`, and more with zero internet connection.
- **Dual-Mode Execution (12 Languages):** Run **Offline** interactively on your device or switch to **Online native compilers** (GCC 13, G++, OpenJDK 21, CPython 3.13, Go, Rust via Wandbox) when you want full desktop standard libraries.
- **VS Code-Style Unified Interactive Terminal:** Output and live `stdin` input live inside **one single terminal panel** — handles multiple sequential `scanf`, `cin`, `Scanner`, and `input()` prompts naturally without juggling separate tabs.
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
git clone https://github.com/RaceAnime/code-studio.git
cd code-studio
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
