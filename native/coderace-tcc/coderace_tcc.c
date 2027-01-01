/*
 * Code Race Offline C Runner (powered by TinyCC + Android Bionic)
 * Usage: libtcc.so <sysroot_dir> <source_file.c> [user_args...]
 *
 * - Runs completely offline with full Android Bionic C standard libraries
 *   (stdio.h, stdlib.h, string.h, math.h, ctype.h, limits.h, stdint.h,
 *    stdbool.h, time.h, errno.h, assert.h, signal.h, setjmp.h, locale.h,
 *    unistd.h, fcntl.h, dirent.h, pthread.h, regex.h, sys/..., etc.)
 * - Disables stdout/stderr/stdin buffering so interactive prompts flush immediately.
 * - Uses strict W^X (CONFIG_RUNMEM_RO=1) + Scudo-safe mmap/munmap in libtcc.
 */
#include <dlfcn.h>
#include <errno.h>
#include <libtcc.h>
#include <limits.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static void on_tcc_error(void *opaque, const char *msg) {
    (void)opaque;
    if (msg && *msg) {
        fprintf(stderr, "%s\n", msg);
        fflush(stderr);
    }
}

static void join_path(char *dst, size_t cap, const char *base, const char *rel) {
    snprintf(dst, cap, "%s/%s", base, rel);
}

int main(int argc, char **argv) {
    /* Crucial for interactive terminal: zero buffering! */
    setvbuf(stdin, NULL, _IONBF, 0);
    setvbuf(stdout, NULL, _IONBF, 0);
    setvbuf(stderr, NULL, _IONBF, 0);

    if (argc < 3) {
        fprintf(stderr, "Usage: %s <sysroot_dir> <source.c> [args...]\n", argv[0]);
        return 2;
    }

    const char *sysroot = argv[1];
    const char *source_file = argv[2];

    /* Ensure Bionic shared libraries are loaded globally for dlsym lookup */
    dlopen("libc.so", RTLD_NOW | RTLD_GLOBAL);
    dlopen("libm.so", RTLD_NOW | RTLD_GLOBAL);
    dlopen("libdl.so", RTLD_NOW | RTLD_GLOBAL);

    TCCState *s = tcc_new();
    if (!s) {
        fprintf(stderr, "Code Race TCC error: could not initialize compiler\n");
        return 1;
    }

    tcc_set_error_func(s, NULL, on_tcc_error);

    char tcc_dir[PATH_MAX];
    char tcc_inc[PATH_MAX];
    char bionic_inc[PATH_MAX];
    char arch_inc[PATH_MAX];
    char compat_h[PATH_MAX];
    char opt_buf[PATH_MAX + 32];

    join_path(tcc_dir, sizeof(tcc_dir), sysroot, "tcc");
    join_path(tcc_inc, sizeof(tcc_inc), sysroot, "tcc/include");
    join_path(bionic_inc, sizeof(bionic_inc), sysroot, "include");
#if defined(__aarch64__)
    join_path(arch_inc, sizeof(arch_inc), sysroot, "include/aarch64-linux-android");
#elif defined(__arm__)
    join_path(arch_inc, sizeof(arch_inc), sysroot, "include/arm-linux-androideabi");
#elif defined(__x86_64__)
    join_path(arch_inc, sizeof(arch_inc), sysroot, "include/x86_64-linux-android");
#else
    join_path(arch_inc, sizeof(arch_inc), sysroot, "include/aarch64-linux-android");
#endif
    join_path(compat_h, sizeof(compat_h), sysroot, "tcc/coderace_compat.h");

    /* CRITICAL: set lib path & -nostdinc BEFORE tcc_set_output_type so {B} expands to sysroot/tcc! */
    tcc_set_lib_path(s, tcc_dir);
    tcc_set_options(s, "-nostdinc");
    tcc_set_output_type(s, TCC_OUTPUT_MEMORY);
    tcc_add_library_path(s, tcc_dir);

    /* Order matters: TCC builtins first, then Bionic headers, then arch-specific headers */
    tcc_add_sysinclude_path(s, tcc_inc);
    tcc_add_sysinclude_path(s, bionic_inc);
    tcc_add_sysinclude_path(s, arch_inc);

    /* Core preprocessor defines for Android API 26+ Bionic compatibility */
    tcc_define_symbol(s, "__ANDROID__", "1");
    tcc_define_symbol(s, "__ANDROID_API__", "26");
    tcc_define_symbol(s, "_GNU_SOURCE", "1");
    tcc_define_symbol(s, "__BIONIC__", "1");
#if defined(__aarch64__)
    tcc_define_symbol(s, "__LP64__", "1");
    tcc_define_symbol(s, "__aarch64__", "1");
#elif defined(__arm__)
    tcc_define_symbol(s, "__arm__", "1");
#elif defined(__x86_64__)
    tcc_define_symbol(s, "__LP64__", "1");
    tcc_define_symbol(s, "__x86_64__", "1");
#endif
    tcc_undefine_symbol(s, "_FORTIFY_SOURCE");

    /* Register stdio FILE* pointers & __errno (do NOT register exit — runmain.o provides it!) */
    tcc_add_symbol(s, "stdin", &stdin);
    tcc_add_symbol(s, "stdout", &stdout);
    tcc_add_symbol(s, "stderr", &stderr);
    tcc_add_symbol(s, "__errno", __errno);

    /* Auto-include compatibility shim for Bionic headers (no quotes for tcc_set_options) */
    snprintf(opt_buf, sizeof(opt_buf), "-include %s", compat_h);
    tcc_set_options(s, opt_buf);

    if (tcc_add_file(s, source_file) == -1) {
        tcc_delete(s);
        return 1;
    }

    /* Forward user arguments (argv[2] becomes user's argv[0]); libtcc1.a is loaded from tcc_dir automatically by tcc_run */
    int user_argc = argc - 2;
    char **user_argv = argv + 2;
    int ret = tcc_run(s, user_argc, user_argv);

    fflush(stdout);
    fflush(stderr);
    tcc_delete(s);
    return ret;
}
