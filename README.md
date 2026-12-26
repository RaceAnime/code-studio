# Code Studio

Fast, modern Android IDE & dual-mode code runner supporting **12 languages** with **both Offline interpreters and Online native compilers**.

## Dual Execution Engine
- **Offline Mode (Instant, zero internet):**
  - **C & C++** — built-in core interpreter (`main()`, `printf`/`puts`/`scanf`, `cout`/`cin`, arrays, loops, recursion, `math.h`)
  - **Java** — built-in core interpreter (`System.out.println`/`print`/`printf`, `Scanner`, arrays, recursion, `Math.*`)
  - **Python** — built-in Python 3 core interpreter (lists, dicts, slices, list comprehensions, f-strings, recursion, `math`, `input()`)
  - **JavaScript (ES6+)** — sandboxed offline WebView JS engine
  - **HTML / CSS / JS** — live interactive offline web preview
  - **SQL** — real in-memory Android SQLite engine with ASCII table output
  - **JSON** — instant validator & pretty-printer
- **Online Mode (Full native compilers via Wandbox, no API key required):**
  - **GCC 13.2** (C & C++), **OpenJDK 21** (Java), **CPython 3.13**, **Node.js 20**, **TypeScript 5.6**, **Go 1.24**, **Rust 1.99**, **SQLite 3.46**, and **Bash**.
- **Auto Mode (Default):** Runs Offline-capable languages instantaneously on device and routes Go/Rust/TS/Bash to Online compilers automatically.

## Features
- Live syntax highlighting for all 12 languages with line numbers
- Light & Dark obsidian-cyan glass themes
- Quick coding symbol bar (`Tab`, `{}`, `()`, `[]`, `;`, `->`, `<<`, `>>`, `&&`, `||`, etc.)
- Multi-file local workspace with starter templates, import, save to `Downloads/CodeStudio`, and share
- Dedicated `Input` (`stdin`) tab and live `Preview` tab
