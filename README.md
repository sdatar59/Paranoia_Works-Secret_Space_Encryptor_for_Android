# Secret Space Encryptor for Android

- As of version 3.0.3.1, the standard Google Android NDK can be used to build native code (tested on version: 25.1.8937393).
- BLAKE3 note: Rust currently does not allow reproducible builds, so a single-threaded C version (..\CryptoLibs\jni-Blake3) is used by an automatic script. If you want to use multi-threaded libraries (..\CryptoLibs\jni-Blake3mt), you must build them separately.

