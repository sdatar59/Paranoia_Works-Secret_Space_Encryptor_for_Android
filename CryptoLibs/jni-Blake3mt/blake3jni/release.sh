#!/bin/bash

set -e

GIT_COMMIT_HASH=$(git rev-parse --verify HEAD | tr -d '\n')

export RUSTFLAGS="--cfg uuid_unstable"
export RUSTFLAGS="$RUSTFLAGS --remap-path-prefix=$HOME/.cargo/=/.cargo/"
#export RUSTFLAGS="$RUSTFLAGS --remap-path-prefix=$PWD/=/blake3jni/$GIT_COMMIT_HASH/"
export RUSTFLAGS="$RUSTFLAGS --remap-path-prefix=$(dirname `pwd`)/=/jni-Blake3mt/"
# 16KB max-page-size flag dropped — NDK r29 handles 16 KB pages natively.

# blake3mt is built for android-21 (app minSdk 21), but Android's dynamic linker only
# supports GNU-hash for dlopen() from API 23 (Android 6.0). A gnu-ONLY .so therefore fails
# to load on API 21-22, silently degrading to the slow pure-Java MAC there. --hash-style=both
# emits BOTH the sysv .hash (used by API 21-22) and the .gnu.hash (used by API 23+), so the
# lib loads across the full minSdk-21 range. This is host-independent and deterministic, so it
# stays byte-reproducible against the F-Droid (Debian) buildserver. (Was previously forced to
# gnu-only on Debian; that was valid only while this lib targeted API >= 23.)
export RUSTFLAGS="$RUSTFLAGS -C link-args=-Wl,--hash-style=both"

echo "RUSTFLAGS: $RUSTFLAGS"
# https://github.com/briansmith/ring/issues/715 ?
# export CFLAGS="-fdebug-prefix-map=$(pwd)=." 

find -L $ANDROID_NDK_ROOT -name libunwind.a -execdir sh -c 'echo "INPUT(-lunwind)" > libgcc.a' \;

ANDROID_NDK_TOOLCHAIN_BIN=$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/bin
export AR=$ANDROID_NDK_TOOLCHAIN_BIN/llvm-ar

ANDROID_ABI=$1

case "$ANDROID_ABI" in
arm64-v8a)
    RUST_TARGET="aarch64-linux-android"
    export CC=$ANDROID_NDK_TOOLCHAIN_BIN/aarch64-linux-android21-clang
    export CXX=$ANDROID_NDK_TOOLCHAIN_BIN/aarch64-linux-android21-clang++
    export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER=$ANDROID_NDK_TOOLCHAIN_BIN/aarch64-linux-android21-clang
    ;;
armeabi-v7a)
    RUST_TARGET="armv7-linux-androideabi"
    export CC=$ANDROID_NDK_TOOLCHAIN_BIN/armv7a-linux-androideabi21-clang
    export CXX=$ANDROID_NDK_TOOLCHAIN_BIN/armv7a-linux-androideabi21-clang++
    export CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER=$ANDROID_NDK_TOOLCHAIN_BIN/armv7a-linux-androideabi21-clang
    ;;
x86_64)
    RUST_TARGET="x86_64-linux-android"
    export CC=$ANDROID_NDK_TOOLCHAIN_BIN/x86_64-linux-android21-clang
    export CXX=$ANDROID_NDK_TOOLCHAIN_BIN/x86_64-linux-android21-clang++
    export CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER=$ANDROID_NDK_TOOLCHAIN_BIN/x86_64-linux-android21-clang
    ;;
x86)
    RUST_TARGET="i686-linux-android"
    export CC=$ANDROID_NDK_TOOLCHAIN_BIN/i686-linux-android21-clang
    export CXX=$ANDROID_NDK_TOOLCHAIN_BIN/i686-linux-android21-clang++
    export CARGO_TARGET_I686_LINUX_ANDROID_LINKER=$ANDROID_NDK_TOOLCHAIN_BIN/i686-linux-android21-clang
    ;;
*)
    echo "Unsupported"
    exit 1
esac

echo "Rust target: $RUST_TARGET"
echo "Current Dir: $PWD"
cargo fetch
if [ "$ANDROID_ABI" = "arm64-v8a" ]; then
	cargo build --target $RUST_TARGET --features neon --verbose --release --frozen --locked
else
	cargo build --target $RUST_TARGET --verbose --release --frozen --locked
fi
mkdir -p ../../../MainApp/TempLibs/$ANDROID_ABI
cp target/$RUST_TARGET/release/libblake3mt.so ../../../MainApp/TempLibs/$ANDROID_ABI