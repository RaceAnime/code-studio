/*
 * Code Race Compatibility Shim for TinyCC + Android NDK Bionic Headers
 * Auto-included before user code so ALL standard C headers parse cleanly with TCC.
 */
#ifndef _CODERACE_COMPAT_H
#define _CODERACE_COMPAT_H

/* Ensure Clang/GCC nullability & extension qualifiers never trip TCC */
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
#ifndef __volatile__
#define __volatile__ volatile
#endif
#ifndef __asm__
#define __asm__(x)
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

/* Disable Bionic Clang-only fortify/overload wrappers and diagnose_if */
#ifndef _FORTIFY_SOURCE
#undef _FORTIFY_SOURCE
#endif
#ifndef __BIONIC_FORTIFY_ENABLE
#undef __BIONIC_FORTIFY_ENABLE
#endif
#ifndef __overloadable
#define __overloadable
#endif
#ifndef __clang_error_if
#define __clang_error_if(cond, msg)
#endif
#ifndef __clang_warning_if
#define __clang_warning_if(cond, msg)
#endif
#ifndef __enable_if
#define __enable_if(cond, msg)
#endif
#ifndef __pass_object_size0
#define __pass_object_size0
#endif
#ifndef __pass_object_size1
#define __pass_object_size1
#endif
#ifndef __pass_dynamic_object_size0
#define __pass_dynamic_object_size0
#endif
#ifndef __pass_dynamic_object_size1
#define __pass_dynamic_object_size1
#endif
#ifndef __BIONIC_DISABLE_MALLOC_USABLE_SIZE_FORTIFY_WARNINGS
#define __BIONIC_DISABLE_MALLOC_USABLE_SIZE_FORTIFY_WARNINGS 1
#endif

/* Map GNU/Clang builtin attributes that Bionic headers attach to declarations */
#ifndef __INTRODUCED_IN
#define __INTRODUCED_IN(api_level)
#endif
#ifndef __INTRODUCED_IN_ARM
#define __INTRODUCED_IN_ARM(api_level)
#endif
#ifndef __INTRODUCED_IN_X86
#define __INTRODUCED_IN_X86(api_level)
#endif
#ifndef __INTRODUCED_IN_NO_GUARD_FOR_NDK
#define __INTRODUCED_IN_NO_GUARD_FOR_NDK(api_level)
#endif
#ifndef __DEPRECATED_IN
#define __DEPRECATED_IN(api_level, msg)
#endif
#ifndef __REMOVED_IN
#define __REMOVED_IN(api_level, msg)
#endif
#ifndef __BIONIC_AVAILABILITY_GUARD
#define __BIONIC_AVAILABILITY_GUARD(api_level) 1
#endif
#ifndef __RENAME
#define __RENAME(x) __asm__(#x)
#endif
#ifndef __printflike
#define __printflike(x, y)
#endif
#ifndef __scanflike
#define __scanflike(x, y)
#endif
#ifndef __wur
#define __wur
#endif
#ifndef __returns_nonnull
#define __returns_nonnull
#endif
#ifndef __alloc_size
#define __alloc_size(...)
#endif
#ifndef __result_use_check
#define __result_use_check
#endif
#ifndef __noreturn
#define __noreturn
#endif
#ifndef __dead2
#define __dead2
#endif
#ifndef __pure2
#define __pure2
#endif
#ifndef __unused
#define __unused
#endif
#ifndef __used
#define __used
#endif
#ifndef __packed
#define __packed __attribute__((__packed__))
#endif
#ifndef __aligned
#define __aligned(x) __attribute__((__aligned__(x)))
#endif
#ifndef __always_inline
#define __always_inline static __inline
#endif
#ifndef __BIONIC_CAST
#define __BIONIC_CAST(_k, _t, _v) ((_t)(_v))
#endif
#ifndef __BIONIC_ALIGN
#define __BIONIC_ALIGN(__value, __alignment) (((__value) + (__alignment)-1) & ~((__alignment)-1))
#endif
#ifndef __inline_extern
#define __inline_extern static __inline
#endif

/* Tell Bionic headers not to use Clang-only _Float16 / __fp16 / __bf16 intrinsics */
#ifndef __ANDROID_API__
#define __ANDROID_API__ 26
#endif
#ifndef __BIONIC_NO_PAGE_SIZE_MACRO
#define __BIONIC_NO_PAGE_SIZE_MACRO 1
#endif

/* Basic builtins sometimes referenced in Bionic inline macros */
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
