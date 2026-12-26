#!/usr/bin/env python3
"""Patch TinyCC tccrun.c and tccelf.c for Android Scudo-safe W^X and direct Bionic dlsym."""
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

    # 1. Include dlfcn.h on Android for direct libc/libm/libdl symbol lookup
    inc_anchor = '#include "tcc.h"'
    if inc_anchor in esrc and "<dlfcn.h>" not in esrc:
        esrc = esrc.replace(
            inc_anchor,
            '#include "tcc.h"\n#if defined(__ANDROID__)\n#include <dlfcn.h>\n#endif',
            1,
        )

    # 2. On Android TCC_OUTPUT_MEMORY (-run), resolve directly via dlopen("libc.so"/"libm.so"/"libdl.so")
    #    because Android's linker namespace can return NULL for RTLD_DEFAULT.
    old_dlsym = (
        "                if (!s1->nostdlib)\n"
        "                    addr = dlsym(RTLD_DEFAULT, name_ud);"
    )
    new_dlsym = (
        "                if (!s1->nostdlib)\n"
        "                    addr = dlsym(RTLD_DEFAULT, name_ud);\n"
        "#if defined(__ANDROID__)\n"
        "                if (addr == NULL) {\n"
        "                    static void *bionic_libs[4];\n"
        "                    static int bionic_init = 0;\n"
        "                    int bi;\n"
        "                    if (!bionic_init) {\n"
        "                        bionic_init = 1;\n"
        "                        bionic_libs[0] = dlopen(\"libc.so\", RTLD_LAZY | RTLD_GLOBAL);\n"
        "                        bionic_libs[1] = dlopen(\"libm.so\", RTLD_LAZY | RTLD_GLOBAL);\n"
        "                        bionic_libs[2] = dlopen(\"libdl.so\", RTLD_LAZY | RTLD_GLOBAL);\n"
        "                        bionic_libs[3] = dlopen(NULL, RTLD_LAZY);\n"
        "                    }\n"
        "                    for (bi = 0; bi < 4 && addr == NULL; bi++) {\n"
        "                        if (bionic_libs[bi])\n"
        "                            addr = dlsym(bionic_libs[bi], name_ud);\n"
        "                    }\n"
        "                }\n"
        "#endif"
    )
    if old_dlsym not in esrc:
        raise SystemExit("ERROR: could not find dlsym(RTLD_DEFAULT, name_ud) in tccelf.c")
    esrc = esrc.replace(old_dlsym, new_dlsym, 1)

    # 3. Skip parsing /system/lib64/libc.so and libpthread.so on disk in TCC_OUTPUT_MEMORY mode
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
    print("Patched tccelf.c successfully (direct Bionic dlsym + skip /system/lib64/libc.so).")
