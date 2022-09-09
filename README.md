# Secret Space Encryptor for Android

- CrystaX NDK (latest version 10.3.2 - https://www.crystax.net) has to be used to build native code.
- BLAKE3 note: CrystaX NDK is not able to build sources from Rust, so a single-threaded C version (..\CryptoLibs\jni-Blake3\) is built by an automatic script. If you want to use multi-threaded libraries (..\CryptoLibs\jni-Blake3mt\), you must build them separately.

