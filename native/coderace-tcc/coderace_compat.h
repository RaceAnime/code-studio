/*
 * Code Race Compatibility Shim for TinyCC + Android NDK Bionic Headers
 * Minimal macros only for Clang-only features not built into TCC.
 */
#ifndef _CODERACE_COMPAT_H
#define _CODERACE_COMPAT_H

#ifndef _Nullable
#define _Nullable
#endif
#ifndef _Nonnull
#define _Nonnull
#endif
#ifndef _Null_unspecified
#define _Null_unspecified
#endif
#ifndef __null_unspecified
#define __null_unspecified
#endif
#ifndef __nullable
#define __nullable
#endif
#ifndef __nonnull
#define __nonnull(x)
#endif
#ifndef __extension__
#define __extension__
#endif
#ifndef __restrict
#define __restrict
#endif
#ifndef __restrict__
#define __restrict__
#endif

/* Clang feature-check macros used inside Android Bionic headers */
#ifndef __has_feature
#define __has_feature(x) 0
#endif
#ifndef __has_extension
#define __has_extension(x) 0
#endif
#ifndef __has_attribute
#define __has_attribute(x) 0
#endif
#ifndef __has_builtin
#define __has_builtin(x) 0
#endif
#ifndef __has_declspec_attribute
#define __has_declspec_attribute(x) 0
#endif
#ifndef __has_include
#define __has_include(x) 0
#endif

#ifndef __ANDROID_API__
#define __ANDROID_API__ 26
#endif
#ifndef __BIONIC_NO_PAGE_SIZE_MACRO
#define __BIONIC_NO_PAGE_SIZE_MACRO 1
#endif
#ifndef __BIONIC_DISABLE_MALLOC_USABLE_SIZE_FORTIFY_WARNINGS
#define __BIONIC_DISABLE_MALLOC_USABLE_SIZE_FORTIFY_WARNINGS 1
#endif
#ifndef BIONIC_IOCTL_NO_SIGNEDNESS_OVERLOAD
#define BIONIC_IOCTL_NO_SIGNEDNESS_OVERLOAD 1
#endif

#ifndef __builtin_expect
#define __builtin_expect(expr, expected) (expr)
#endif
#ifndef __builtin_unreachable
#define __builtin_unreachable() ((void)0)
#endif
#ifndef __builtin_assume_aligned
#define __builtin_assume_aligned(ptr, ...) (ptr)
#endif

#endif /* _CODERACE_COMPAT_H */
