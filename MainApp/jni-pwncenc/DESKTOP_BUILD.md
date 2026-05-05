# Desktop build recipe (Linux / macOS / Windows x86_64)

The hybrid library compiles for desktop OSes as well as Android. To get
**hardware-accelerated AES (AES-NI), SHA (SHA-NI), CLMUL** and the full
performance of our bitslice Serpent on x86_64 desktops, build with these
flags. Android is unaffected — its build comes from `Android.mk` /
`Application.mk` which are kept separate.

## Required compile flags (gcc / clang on x86_64)

```
-std=c++17 -O3
-mavx2 -msse4.2 -mssse3 -maes -mpclmul -msha
-DNDEBUG
```

`-mavx2` enables the 8-way 256-bit YMM bitslice Serpent path (~2× the
4-way SSE path). The AVX2 code is gated at runtime by `HasAVX2()`, but
the binary will use AVX2 instructions in *any* function the compiler
chose to widen — so the resulting binary requires an AVX2-capable host
to run. Drop `-mavx2` if you need to deploy to pre-Haswell CPUs.

**Do NOT define `CRYPTOPP_DISABLE_ASM`.** That macro turns off Crypto++'s
inline-assembly-AND-intrinsics paths for AES-NI, CLMUL, SHA-NI, etc.

## Required source files

All `.cpp` files in this directory. The two SIMD files
(`rijndael_simd.cpp`, `shacal2_simd.cpp`) carry the AES-NI and SHA-NI
implementations respectively. Without them, the build links a software
fallback and AES drops from ~10 GiB/s to ~330 MiB/s, SHACAL-2 from
~1 GiB/s to ~340 MiB/s.

## Per-OS notes

### Linux (gcc/clang)

```bash
g++ -std=c++17 -O3 -mavx2 -msse4.2 -mssse3 -maes -mpclmul -msha -DNDEBUG \
    -I. *.cpp app.cpp -o app
```

### macOS (clang)

Same flags. macOS x86_64 ships with a clang that supports them since
~Xcode 9. For Apple Silicon (arm64) builds, use `-march=armv8-a+crypto`
instead of the x86 flags — Crypto++'s ARMv8-AES path activates
automatically via the same `rijndael_simd.cpp` (the file contains both
x86 AES-NI and ARMv8-AES implementations gated by feature macros).

### Windows (MSVC)

MSVC autoenables AES-NI / SHA-NI based on the target arch. Use:

```
/std:c++17 /O2 /D NDEBUG /arch:AVX2
```

`/arch:AVX2` defines all the feature macros Crypto++ checks (`__AES__`,
`__SSE4_2__`, `__SHA__` via MSVC's mappings). For non-AVX2 deployment,
use `/arch:SSE2` and define the macros explicitly:

```
/std:c++17 /O2 /D NDEBUG /D__AES__ /D__SSE4_2__ /D__SHA__ /D__PCLMUL__
```

### Windows (mingw-gcc)

Same as Linux gcc.

## Verified throughput (host x86_64 with full SIMD flags, 1 MiB CTR)

| Cipher | Software fallback | SSE (4-way) | AVX2 (8-way) |
|---|---:|---:|---:|
| AES-256 (AES-NI) | 327 | 9,953 | 9,903 |
| SHACAL-2-512 (SHA-NI) | 341 | 1,015 | 1,040 |
| Serpent-256 (Tnepres bitslice) | 153 | 395 | **823** |
| RC6-256 | 345 | 326 | 335 |
| Blowfish-256 | 211 | 201 | 205 |
| Twofish-256 | 323 | 313 | 315 |
| GOST-256 | 111 | 105 | 109 |
| Blowfish-448 | 210 | 205 | 204 |
| Threefish-1024 | 749 | 764 | 737 |

The accelerated ciphers (AES, SHACAL-2, Serpent) are the ones with
hardware support or a SIMD bitslice path. The rest are scalar in
both Crypto++ and Botan and don't benefit from SIMD flags.

## Comparison with Botan 3.x native (host x86_64, full SIMD flags)

| Implementation | Serpent CTR MiB/s |
|---|---:|
| OLD (Crypto++ 5.6.2 scalar) | 144 |
| NEW SSE (Crypto++ 8.9 + 4-way bitslice) | 395 |
| **NEW AVX2 (Crypto++ 8.9 + 8-way bitslice)** | **823** |
| Botan 3.x native (8-way AVX2) | 909 |

The AVX2 path closes ~90 % of the gap to Botan's native AVX2 Serpent.
The remaining ~10 % is likely round-loop scheduling differences.
