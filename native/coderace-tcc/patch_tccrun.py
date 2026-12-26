#!/usr/bin/env python3
"""Patch TinyCC tccrun.c to allocate JIT pages via mmap/munmap instead of malloc/free.

This prevents mprotect(PROT_READ|PROT_EXEC) from touching Android Scudo allocator
pages on Android 11–16 devices (and honors dynamic 4KB / 16KB PAGESIZE).
"""
import sys

path = sys.argv[1]
with open(path, "r", encoding="utf-8") as f:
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

# Also ensure CONFIG_RUNMEM_RO defaults to 1 on Android
old_ro = "# ifdef __APPLE__"
new_ro = "# if defined(__APPLE__) || defined(__ANDROID__)"
if old_ro in src:
    src = src.replace(old_ro, new_ro, 1)

with open(path, "w", encoding="utf-8") as f:
    f.write(src)

print("Patched tccrun.c successfully for Android Scudo-safe W^X mmap/munmap.")
