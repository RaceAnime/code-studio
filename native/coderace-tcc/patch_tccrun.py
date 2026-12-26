#!/usr/bin/env python3
"""Patch TinyCC tccrun.c and tccelf.c for Android Scudo-safe W^X and in-memory libc lookup."""
import sys

tccrun_path = sys.argv[1]
tccelf_path = sys.argv[2] if len(sys.argv) > 2 else None

with open(tccrun_path, "r", encoding="utf-8") as f:
    src = f.read()

old_alloc = "    ptr = tcc_malloc(size += PAGESIZE); /* one extra page to align malloc memory */"
new_alloc = (
    "    size = PAGEALIGN(size);\n"
    "    ptr = mmap(NULL, size, PROT_READ | PROT_WRITE, MAP_PRIVATE | MAP_ANONYMOUS, -1, 0);\n"
    "    if (ptr == MAP_FAILED)\n"
    "        return tcc_error_noabort(\"tccrun: mmap failed\");"
)

old_free = (
    "    /* unprotect memory to make it usable for malloc again */\n"
    "    protect_pages((void*)PAGEALIGN(ptr), size - PAGESIZE, 2 /*rw*/);\n"
    "    tcc_free(ptr);"
)
new_free = "    munmap(ptr, size);"

if old_alloc not in src:
    raise SystemExit("ERROR: could not find malloc allocation line in tccrun.c")
if old_free not in src:
    raise SystemExit("ERROR: could not find free block in tccrun.c")

src = src.replace(old_alloc, new_alloc, 1).replace(old_free, new_free, 1)

old_ro = "# ifdef __APPLE__"
new_ro = "# if defined(__APPLE__) || defined(__ANDROID__)"
if old_ro in src:
    src = src.replace(old_ro, new_ro, 1)

with open(tccrun_path, "w", encoding="utf-8") as f:
    f.write(src)
print("Patched tccrun.c successfully for Android Scudo-safe W^X mmap/munmap.")

if tccelf_path:
    with open(tccelf_path, "r", encoding="utf-8") as f:
        esrc = f.read()

    # On Android TCC_OUTPUT_MEMORY (-run), libc/pthread are already loaded in-process
    # and resolved via dlsym(RTLD_DEFAULT, ...). Do NOT try to parse /system/lib64/libc.so!
    old_libc = '        tcc_add_library(s1, "c");'
    new_libc = (
        '        if (s1->output_type != TCC_OUTPUT_MEMORY)\n'
        '            tcc_add_library(s1, "c");'
    )
    if old_libc not in esrc:
        raise SystemExit("ERROR: could not find tcc_add_library(s1, \"c\") in tccelf.c")
    esrc = esrc.replace(old_libc, new_libc, 1)

    old_pth = (
        '        if (lpthread)\n'
        '            tcc_add_library(s1, "pthread");'
    )
    new_pth = (
        '        if (lpthread && s1->output_type != TCC_OUTPUT_MEMORY)\n'
        '            tcc_add_library(s1, "pthread");'
    )
    if old_pth in esrc:
        esrc = esrc.replace(old_pth, new_pth, 1)

    with open(tccelf_path, "w", encoding="utf-8") as f:
        f.write(esrc)
    print("Patched tccelf.c successfully to skip /system/lib64/libc.so in TCC_OUTPUT_MEMORY mode.")
