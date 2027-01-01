/*
 * Day Coder Offline Python 3.14 Launcher (PEP 738 official Android CPython)
 * Usage: libdaypy.so <stdlib_dir> <native_lib_dir> <script.py> [args...]
 *
 * - Runs completely offline with full official CPython 3.14.0 standard library.
 * - Disables stdout/stderr/stdin buffering so interactive input() prompts flush
 *   immediately in Day Coder's unified terminal.
 * - Configures PYTHONHOME, PYTHONPATH, and DAYPY_NATIVELIB so sitecustomize.py
 *   loads all bundled lib-dynload native extensions safely from nativeLibraryDir
 *   (Android 10+ W^X compliant).
 */
#define PY_SSIZE_T_CLEAN
#include <Python.h>
#include <stdio.h>
#include <stdlib.h>

int main(int argc, char **argv) {
    setvbuf(stdin, NULL, _IONBF, 0);
    setvbuf(stdout, NULL, _IONBF, 0);
    setvbuf(stderr, NULL, _IONBF, 0);

    if (argc < 4) {
        fprintf(stderr, "Usage: %s <stdlib_dir> <native_lib_dir> <script.py> [args...]\n", argv[0]);
        return 2;
    }

    const char *stdlib_dir = argv[1];
    const char *native_lib_dir = argv[2];
    const char *script_file = argv[3];

    setenv("PYTHONHOME", stdlib_dir, 1);
    setenv("PYTHONPATH", stdlib_dir, 1);
    setenv("DAYPY_NATIVELIB", native_lib_dir, 1);
    setenv("PYTHONUNBUFFERED", "1", 1);
    setenv("PYTHONDONTWRITEBYTECODE", "1", 1);
    setenv("PYTHONIOENCODING", "utf-8", 1);
    setenv("PYTHONUTF8", "1", 1);
    setenv("HOME", stdlib_dir, 0);
    /* Do NOT point TMPDIR at /data/local/tmp (unwritable for normal Android apps) */
    if (!getenv("TMPDIR")) {
        setenv("TMPDIR", stdlib_dir, 1);
    }

    /* Forward argv: script_file + any user args */
    int py_argc = argc - 3;
    char **py_argv = (char **)calloc((size_t)(py_argc + 2), sizeof(char *));
    if (!py_argv) {
        fprintf(stderr, "Day Coder Python: out of memory\n");
        return 1;
    }
    /* CRITICAL: Pass the REAL executable path (argv[0] = libdaypy.so) so CPython 3.14's
     * _android_support.init_streams() sees non-empty sys.executable and does NOT redirect
     * sys.stdout/sys.stderr away from our ProcessBuilder pipes into Android logcat! */
    py_argv[0] = argv[0];
    py_argv[1] = (char *)script_file;
    for (int i = 1; i < py_argc; i++) {
        py_argv[i + 1] = argv[3 + i];
    }

    int ret = Py_BytesMain(py_argc + 1, py_argv);
    fflush(stdout);
    fflush(stderr);
    free(py_argv);
    return ret;
}
