// pwncenc.cpp - JNI bridge for the SSE native crypto library
// Crypto++ 8.9.0 subset + Tnepres-flavoured Serpent + Botan-bitslice Serpent.
//
// Algorithm code map (must match Encryptor.java AlgorithmBean innerCode):
//   0 AES-256 | 1 RC6-256 | 2 Serpent | 3 Blowfish-256 | 4 Twofish-256
//   5 GOST | 6 Blowfish-448 | 7 Threefish-1024 | 8 SHACAL-2
//
// Serpent flavor selector (the trailing `serpentMode` param on _v2 JNI entries):
//   0 = Tnepres (legacy / default — byte-reversal at key + I/O boundaries; matches
//                OLD 5.6.2 jni-pwncenc behaviour for both CBC-style and CTR-style
//                xorBlock semantics, since the new code's uniform Tnepres-at-
//                boundaries collapses OLD's modeCode 0 and 1 into one path that
//                produces identical wire output for the JNI usage pattern.)
//   1 = Standard Crypto++ Serpent (no byte-reversal; for new file formats).
// Implementation: passed through SetKey via NameValuePairs("SerpentMode", mode).
// Non-Serpent ciphers ignore it. Old (non-_v2) JNI entries forward with mode=0.

#include <jni.h>
#include "aes.h"
#include "rc6.h"
#include "serpent.h"
#include "blowfish.h"
#include "twofish.h"
#include "gost.h"
#include "threefish.h"
#include "shacal2.h"
#include "modes.h"
#include "eax.h"
#include "filters.h"
#include "secblock.h"
#include "argnames.h"
#include "zstd.h"     // libzstd (pure C) folded into this library - Zstandard JNI bridge below
#include <cstdlib>

using namespace CryptoPP;
typedef CryptoPP::byte byte;

// ---- Templated cipher dispatchers (one body per mode/direction) ----
//
// All dispatchers accept a trailing `serpentMode` (0=Tnepres default, 1=Standard).
// The value is passed via NameValuePairs to UncheckedSetKey; non-Serpent ciphers
// silently ignore the parameter.

template <class Cipher>
static void cbc_enc(byte* iv, jsize ivlen, byte* key, jsize keylen, byte* data, jsize len, int serpentMode = 0) {
    typename CBC_Mode<Cipher>::Encryption m;
    AlgorithmParameters params = MakeParameters
        (Name::IV(),     ConstByteArrayParameter((const byte*)iv, ivlen, false))
        ("SerpentMode",  serpentMode, /*throwIfNotUsed=*/false);
    m.SetKey((const byte*)key, keylen, params);
    m.ProcessData(data, data, len);
}
template <class Cipher>
static void cbc_dec(byte* iv, jsize ivlen, byte* key, jsize keylen, byte* data, jsize len, int serpentMode = 0) {
    typename CBC_Mode<Cipher>::Decryption m;
    AlgorithmParameters params = MakeParameters
        (Name::IV(),     ConstByteArrayParameter((const byte*)iv, ivlen, false))
        ("SerpentMode",  serpentMode, /*throwIfNotUsed=*/false);
    m.SetKey((const byte*)key, keylen, params);
    m.ProcessData(data, data, len);
}
template <class Cipher>
static void ctr_xform(byte* iv, jsize ivlen, byte* key, jsize keylen, byte* data, jsize len, int serpentMode = 0) {
    // CTR is symmetric; one routine for encrypt and decrypt.
    typename CTR_Mode<Cipher>::Encryption m;
    AlgorithmParameters params = MakeParameters
        (Name::IV(),     ConstByteArrayParameter((const byte*)iv, ivlen, false))
        ("SerpentMode",  serpentMode, /*throwIfNotUsed=*/false);
    m.SetKey((const byte*)key, keylen, params);
    m.ProcessData(data, data, len);
}

// EAX: in-place. Caller passes data buffer of size = plaintext_len + TAG_SIZE.
// Encrypt: first plaintext_len bytes are plaintext; last TAG_SIZE bytes will
// be filled with the MAC.
// Decrypt: same layout; returns true on auth-OK, false on auth-FAIL.
static const jsize EAX_TAG_SIZE = 16;

template <class Cipher>
static void eax_enc(byte* iv, jsize ivlen, byte* key, jsize keylen, byte* data, jsize len, int serpentMode = 0) {
    typename EAX<Cipher>::Encryption e;
    AlgorithmParameters params = MakeParameters
        (Name::IV(),    ConstByteArrayParameter((const byte*)iv, ivlen, false))
        ("SerpentMode", serpentMode, /*throwIfNotUsed=*/false);
    e.SetKey((const byte*)key, keylen, params);
    jsize plaintext_len = len - EAX_TAG_SIZE;
    e.SpecifyDataLengths(0, plaintext_len, 0);
    e.ProcessString(data, data, plaintext_len);
    e.TruncatedFinal(data + plaintext_len, EAX_TAG_SIZE);
}

template <class Cipher>
static bool eax_dec(byte* iv, jsize ivlen, byte* key, jsize keylen, byte* data, jsize len, int serpentMode = 0) {
    typename EAX<Cipher>::Decryption d;
    AlgorithmParameters params = MakeParameters
        (Name::IV(),    ConstByteArrayParameter((const byte*)iv, ivlen, false))
        ("SerpentMode", serpentMode, /*throwIfNotUsed=*/false);
    d.SetKey((const byte*)key, keylen, params);
    jsize plaintext_len = len - EAX_TAG_SIZE;
    d.SpecifyDataLengths(0, plaintext_len, 0);
    d.ProcessString(data, data, plaintext_len);
    return d.TruncatedVerify(data + plaintext_len, EAX_TAG_SIZE);
}


// ---- Threefish-1024 specializations ----
//
// The Java side passes a 144-byte buffer that is the concatenation
//     bytes 0..127  -> 1024-bit key
//     bytes 128..143 -> 128-bit tweak
// (matches the OLD jni-pwncenc-old custom Threefish, which had FixedKeyLength<144>
//  with the comment "key = Key || Tweak"). The official Crypto++ 8.9 Threefish1024
// expects a 128-byte key with the tweak supplied via NameValuePairs(Name::Tweak()).
// These specializations bridge the two conventions so the JNI contract stays
// byte-compatible with files already encrypted by the OLD lib.
//
// `serpentMode` is accepted-and-ignored — Threefish doesn't use it.

template <>
void cbc_enc<Threefish1024>(byte* iv, jsize ivlen, byte* keyAndTweak, jsize keyLen, byte* data, jsize len, int /*serpentMode*/) {
    AlgorithmParameters params = MakeParameters
        (Name::IV(),    ConstByteArrayParameter((const byte*)iv,                ivlen, false))
        (Name::Tweak(), ConstByteArrayParameter((const byte*)(keyAndTweak+128), 16,    false));
    CBC_Mode<Threefish1024>::Encryption m;
    m.SetKey((const byte*)keyAndTweak, 128, params);
    m.ProcessData(data, data, len);
}

template <>
void cbc_dec<Threefish1024>(byte* iv, jsize ivlen, byte* keyAndTweak, jsize keyLen, byte* data, jsize len, int /*serpentMode*/) {
    AlgorithmParameters params = MakeParameters
        (Name::IV(),    ConstByteArrayParameter((const byte*)iv,                ivlen, false))
        (Name::Tweak(), ConstByteArrayParameter((const byte*)(keyAndTweak+128), 16,    false));
    CBC_Mode<Threefish1024>::Decryption m;
    m.SetKey((const byte*)keyAndTweak, 128, params);
    m.ProcessData(data, data, len);
}

template <>
void ctr_xform<Threefish1024>(byte* iv, jsize ivlen, byte* keyAndTweak, jsize keyLen, byte* data, jsize len, int /*serpentMode*/) {
    AlgorithmParameters params = MakeParameters
        (Name::IV(),    ConstByteArrayParameter((const byte*)iv,                ivlen, false))
        (Name::Tweak(), ConstByteArrayParameter((const byte*)(keyAndTweak+128), 16,    false));
    CTR_Mode<Threefish1024>::Encryption m;
    m.SetKey((const byte*)keyAndTweak, 128, params);
    m.ProcessData(data, data, len);
}

template <>
void eax_enc<Threefish1024>(byte* iv, jsize ivlen, byte* keyAndTweak, jsize keyLen, byte* data, jsize len, int /*serpentMode*/) {
    EAX<Threefish1024>::Encryption e;
    AlgorithmParameters params = MakeParameters
        (Name::Tweak(), ConstByteArrayParameter((const byte*)(keyAndTweak+128), 16, false));
    e.SetKey((const byte*)keyAndTweak, 128, params);
    e.Resynchronize((const byte*)iv, ivlen);
    jsize plaintext_len = len - EAX_TAG_SIZE;
    e.SpecifyDataLengths(0, plaintext_len, 0);
    e.ProcessString(data, data, plaintext_len);
    e.TruncatedFinal(data + plaintext_len, EAX_TAG_SIZE);
}

template <>
bool eax_dec<Threefish1024>(byte* iv, jsize ivlen, byte* keyAndTweak, jsize keyLen, byte* data, jsize len, int /*serpentMode*/) {
    EAX<Threefish1024>::Decryption d;
    AlgorithmParameters params = MakeParameters
        (Name::Tweak(), ConstByteArrayParameter((const byte*)(keyAndTweak+128), 16, false));
    d.SetKey((const byte*)keyAndTweak, 128, params);
    d.Resynchronize((const byte*)iv, ivlen);
    jsize plaintext_len = len - EAX_TAG_SIZE;
    d.SpecifyDataLengths(0, plaintext_len, 0);
    d.ProcessString(data, data, plaintext_len);
    return d.TruncatedVerify(data + plaintext_len, EAX_TAG_SIZE);
}

// ---- Cipher dispatch macros ----

#define DISPATCH_VOID(FUNC, IV, IVL, KEY, KEYL, DATA, LEN, SMODE) \
    switch (algorithmCode) { \
        case 0: FUNC<AES>          (IV, IVL, KEY, KEYL, DATA, LEN, SMODE); break; \
        case 1: FUNC<RC6>          (IV, IVL, KEY, KEYL, DATA, LEN, SMODE); break; \
        case 2: FUNC<Serpent>      (IV, IVL, KEY, KEYL, DATA, LEN, SMODE); break; \
        case 3: FUNC<Blowfish>     (IV, IVL, KEY, KEYL, DATA, LEN, SMODE); break; \
        case 4: FUNC<Twofish>      (IV, IVL, KEY, KEYL, DATA, LEN, SMODE); break; \
        case 5: FUNC<GOST>         (IV, IVL, KEY, KEYL, DATA, LEN, SMODE); break; \
        case 6: FUNC<Blowfish>     (IV, IVL, KEY, KEYL, DATA, LEN, SMODE); break; \
        case 7: FUNC<Threefish1024>(IV, IVL, KEY, KEYL, DATA, LEN, SMODE); break; \
        case 8: FUNC<SHACAL2>      (IV, IVL, KEY, KEYL, DATA, LEN, SMODE); break; \
        default: ok = 0; break; \
    }

#define DISPATCH_BOOL(FUNC, IV, IVL, KEY, KEYL, DATA, LEN, SMODE) \
    switch (algorithmCode) { \
        case 0: ok = FUNC<AES>          (IV, IVL, KEY, KEYL, DATA, LEN, SMODE) ? 1 : 0; break; \
        case 1: ok = FUNC<RC6>          (IV, IVL, KEY, KEYL, DATA, LEN, SMODE) ? 1 : 0; break; \
        case 2: ok = FUNC<Serpent>      (IV, IVL, KEY, KEYL, DATA, LEN, SMODE) ? 1 : 0; break; \
        case 3: ok = FUNC<Blowfish>     (IV, IVL, KEY, KEYL, DATA, LEN, SMODE) ? 1 : 0; break; \
        case 4: ok = FUNC<Twofish>      (IV, IVL, KEY, KEYL, DATA, LEN, SMODE) ? 1 : 0; break; \
        case 5: ok = FUNC<GOST>         (IV, IVL, KEY, KEYL, DATA, LEN, SMODE) ? 1 : 0; break; \
        case 6: ok = FUNC<Blowfish>     (IV, IVL, KEY, KEYL, DATA, LEN, SMODE) ? 1 : 0; break; \
        case 7: ok = FUNC<Threefish1024>(IV, IVL, KEY, KEYL, DATA, LEN, SMODE) ? 1 : 0; break; \
        case 8: ok = FUNC<SHACAL2>      (IV, IVL, KEY, KEYL, DATA, LEN, SMODE) ? 1 : 0; break; \
        default: ok = 0; break; \
    }

// ---- JNI exports ----
//
// Two parallel surfaces:
//   * Original entries (encryptByteArrayNC, ...) — backwards compatible. They
//     forward to the v2 entries with serpentMode = 0 (Tnepres).
//   * New _v2 entries (encryptByteArrayNC_v2, ...) — explicit Serpent flavor
//     selection via trailing `int serpentMode`. Other ciphers ignore the value.
// Java callers that need Standard Serpent (new format) must use the _v2 entries.

#define JNI_FN(name) \
    Java_com_paranoiaworks_unicus_android_sse_nativecode_EncryptorNC_##name

extern "C" {

// --- _v2 entries (serpentMode-aware) ---

JNIEXPORT jint JNICALL JNI_FN(encryptByteArrayNC_1v2)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode, jint serpentMode) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jsize dataSize = env->GetArrayLength(dataX);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(cbc_enc, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data, dataSize, (int)serpentMode);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(decryptByteArrayNC_1v2)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode, jint serpentMode) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jsize dataSize = env->GetArrayLength(dataX);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(cbc_dec, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data, dataSize, (int)serpentMode);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(encryptByteArrayCTRNC_1v2)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode, jint serpentMode) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jsize dataSize = env->GetArrayLength(dataX);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(ctr_xform, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data, dataSize, (int)serpentMode);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(decryptByteArrayCTRNC_1v2)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode, jint serpentMode) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jsize dataSize = env->GetArrayLength(dataX);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(ctr_xform, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data, dataSize, (int)serpentMode);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(encryptByteArrayWithParamsCTRNC_1v2)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode, jint offset, jint length, jint serpentMode) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(ctr_xform, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data + offset, length, (int)serpentMode);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(decryptByteArrayWithParamsCTRNC_1v2)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode, jint offset, jint length, jint serpentMode) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(ctr_xform, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data + offset, length, (int)serpentMode);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(encryptByteArrayEAX_1v2)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode, jint serpentMode) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jsize dataSize = env->GetArrayLength(dataX);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(eax_enc, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data, dataSize, (int)serpentMode);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(decryptByteArrayEAX_1v2)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode, jint serpentMode) {
    int ok = 0;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jsize dataSize = env->GetArrayLength(dataX);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_BOOL(eax_dec, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data, dataSize, (int)serpentMode);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

// --- Original entries (serpentMode = 0 / Tnepres) — thin wrappers for backwards compat ---

JNIEXPORT jint JNICALL JNI_FN(encryptByteArrayNC)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode) {
    return JNI_FN(encryptByteArrayNC_1v2)(env, jobj, ivX, keyX, dataX, algorithmCode, 0);
}
JNIEXPORT jint JNICALL JNI_FN(decryptByteArrayNC)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode) {
    return JNI_FN(decryptByteArrayNC_1v2)(env, jobj, ivX, keyX, dataX, algorithmCode, 0);
}
JNIEXPORT jint JNICALL JNI_FN(encryptByteArrayCTRNC)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode) {
    return JNI_FN(encryptByteArrayCTRNC_1v2)(env, jobj, ivX, keyX, dataX, algorithmCode, 0);
}
JNIEXPORT jint JNICALL JNI_FN(decryptByteArrayCTRNC)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode) {
    return JNI_FN(decryptByteArrayCTRNC_1v2)(env, jobj, ivX, keyX, dataX, algorithmCode, 0);
}
JNIEXPORT jint JNICALL JNI_FN(encryptByteArrayWithParamsCTRNC)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode, jint offset, jint length) {
    return JNI_FN(encryptByteArrayWithParamsCTRNC_1v2)(env, jobj, ivX, keyX, dataX, algorithmCode, offset, length, 0);
}
JNIEXPORT jint JNICALL JNI_FN(decryptByteArrayWithParamsCTRNC)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode, jint offset, jint length) {
    return JNI_FN(decryptByteArrayWithParamsCTRNC_1v2)(env, jobj, ivX, keyX, dataX, algorithmCode, offset, length, 0);
}
JNIEXPORT jint JNICALL JNI_FN(encryptByteArrayEAX)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode) {
    return JNI_FN(encryptByteArrayEAX_1v2)(env, jobj, ivX, keyX, dataX, algorithmCode, 0);
}
JNIEXPORT jint JNICALL JNI_FN(decryptByteArrayEAX)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode) {
    return JNI_FN(decryptByteArrayEAX_1v2)(env, jobj, ivX, keyX, dataX, algorithmCode, 0);
}

// --- Zstandard (libzstd) one-shot bridge for NativeZstd (static native methods) ---
// NativeZstd is com.paranoiaworks.sse.NativeZstd (vendored in CompressLibs) on BOTH desktop and
// Android, so the zstd JNI uses one symbol prefix on every platform (unlike the cipher JNI above).
// libzstd is pure C, folded into this single .so so Android keeps one native object / C++ runtime.
// Region-based JNI (no GetByteArrayElements copy-back). compress returns the frame as a new byte[];
// decompress writes exactly originalSize bytes (the ZIP entry's uncompressed size).
#define ZSTD_JNI_FN(name) Java_com_paranoiaworks_sse_NativeZstd_##name
JNIEXPORT jbyteArray JNICALL ZSTD_JNI_FN(compressNative)(JNIEnv *env, jclass cls, jbyteArray input, jint level, jint workers) {
    jsize inLen = env->GetArrayLength(input);
    jbyte *in = (jbyte*) malloc(inLen > 0 ? (size_t)inLen : 1);
    if (in == NULL) return NULL;
    env->GetByteArrayRegion(input, 0, inLen, in);
    size_t bound = ZSTD_compressBound((size_t)inLen);
    void *out = malloc(bound);
    if (out == NULL) { free(in); return NULL; }
    size_t n;
    ZSTD_CCtx *cctx = ZSTD_createCCtx();
    if (cctx == NULL) {
        n = ZSTD_compress(out, bound, in, (size_t)inLen, (int)level);
    } else {
        ZSTD_CCtx_setParameter(cctx, ZSTD_c_compressionLevel, (int)level);
        if (workers > 0) ZSTD_CCtx_setParameter(cctx, ZSTD_c_nbWorkers, (int)workers);
        n = ZSTD_compress2(cctx, out, bound, in, (size_t)inLen);
        ZSTD_freeCCtx(cctx);
    }
    free(in);
    jbyteArray result = NULL;
    if (!ZSTD_isError(n)) {
        result = env->NewByteArray((jsize)n);
        if (result != NULL) env->SetByteArrayRegion(result, 0, (jsize)n, (const jbyte*)out);
    }
    free(out);
    return result;
}
JNIEXPORT jbyteArray JNICALL ZSTD_JNI_FN(decompressNative)(JNIEnv *env, jclass cls, jbyteArray input, jint originalSize) {
    jsize inLen = env->GetArrayLength(input);
    jbyte *in = (jbyte*) malloc(inLen > 0 ? (size_t)inLen : 1);
    if (in == NULL) return NULL;
    env->GetByteArrayRegion(input, 0, inLen, in);
    void *out = malloc(originalSize > 0 ? (size_t)originalSize : 1);
    if (out == NULL) { free(in); return NULL; }
    size_t n = ZSTD_decompress(out, (size_t)originalSize, in, (size_t)inLen);
    free(in);
    jbyteArray result = NULL;
    if (!ZSTD_isError(n) && n == (size_t)originalSize) {
        result = env->NewByteArray(originalSize);
        if (result != NULL) env->SetByteArrayRegion(result, 0, originalSize, (const jbyte*)out);
    }
    free(out);
    return result;
}

// --- Streaming zstd (constant memory; ZIP method-93 data-descriptor format) ---
// A native ZSTD_CCtx*/ZSTD_DCtx* is held across calls via a jlong handle. The encoder feeds input
// chunks (end=true on the last) and gets the compressed output for each; the decoder feeds compressed
// chunks and gets BOUNDED decompressed output per call (it may expand a lot, so the caller loops),
// plus how many input bytes were consumed and whether the zstd frame just ended (frames are
// self-delimiting -> the reader can stop without knowing the compressed size up front).
// Pointer<->jlong via size_t so it is correct on 32-bit (armv7) and 64-bit alike.

JNIEXPORT jlong JNICALL ZSTD_JNI_FN(compressStreamCreate)(JNIEnv *env, jclass cls, jint level, jint workers) {
    ZSTD_CCtx *c = ZSTD_createCCtx();
    if (c == NULL) return 0;
    ZSTD_CCtx_setParameter(c, ZSTD_c_compressionLevel, (int)level);
    if (workers > 0) ZSTD_CCtx_setParameter(c, ZSTD_c_nbWorkers, (int)workers);
    return (jlong)(size_t)c;
}

JNIEXPORT jbyteArray JNICALL ZSTD_JNI_FN(compressStreamUpdate)(JNIEnv *env, jclass cls, jlong handle, jbyteArray input, jint off, jint len, jboolean end) {
    ZSTD_CCtx *c = (ZSTD_CCtx*)(size_t)handle;
    if (c == NULL) return NULL;
    jbyte *in = NULL;
    if (len > 0) { in = (jbyte*) malloc((size_t)len); if (in == NULL) return NULL; env->GetByteArrayRegion(input, off, len, in); }
    ZSTD_inBuffer inb; inb.src = in; inb.size = (size_t)(len > 0 ? len : 0); inb.pos = 0;
    size_t chunk = ZSTD_CStreamOutSize();
    size_t cap = chunk, outLen = 0;
    unsigned char *out = (unsigned char*) malloc(cap);
    if (out == NULL) { free(in); return NULL; }
    ZSTD_EndDirective mode = end ? ZSTD_e_end : ZSTD_e_continue;
    for (;;) {
        if (cap - outLen < chunk) { cap = outLen + chunk; unsigned char *t = (unsigned char*) realloc(out, cap); if (t == NULL) { free(out); free(in); return NULL; } out = t; }
        ZSTD_outBuffer outb; outb.dst = out + outLen; outb.size = cap - outLen; outb.pos = 0;
        size_t ret = ZSTD_compressStream2(c, &outb, &inb, mode);
        if (ZSTD_isError(ret)) { free(out); free(in); return NULL; }
        outLen += outb.pos;
        if (end) { if (ret == 0) break; }                 // flushed everything
        else if (inb.pos == inb.size) break;              // all input consumed
    }
    free(in);
    jbyteArray result = env->NewByteArray((jsize)outLen);
    if (result != NULL && outLen > 0) env->SetByteArrayRegion(result, 0, (jsize)outLen, (const jbyte*)out);
    free(out);
    return result;
}

JNIEXPORT void JNICALL ZSTD_JNI_FN(compressStreamFree)(JNIEnv *env, jclass cls, jlong handle) {
    if (handle != 0) ZSTD_freeCCtx((ZSTD_CCtx*)(size_t)handle);
}

JNIEXPORT jlong JNICALL ZSTD_JNI_FN(decompressStreamCreate)(JNIEnv *env, jclass cls) {
    return (jlong)(size_t) ZSTD_createDCtx();
}

// status[0] <- input bytes consumed; status[1] <- 1 if a frame just completed, else 0.
JNIEXPORT jbyteArray JNICALL ZSTD_JNI_FN(decompressStreamUpdate)(JNIEnv *env, jclass cls, jlong handle, jbyteArray input, jint off, jint len, jintArray status) {
    ZSTD_DCtx *d = (ZSTD_DCtx*)(size_t)handle;
    if (d == NULL) return NULL;
    jbyte *in = NULL;
    if (len > 0) { in = (jbyte*) malloc((size_t)len); if (in == NULL) return NULL; env->GetByteArrayRegion(input, off, len, in); }
    ZSTD_inBuffer inb; inb.src = in; inb.size = (size_t)(len > 0 ? len : 0); inb.pos = 0;
    size_t cap = ZSTD_DStreamOutSize();                   // one bounded output buffer (it may expand a lot)
    unsigned char *out = (unsigned char*) malloc(cap);
    if (out == NULL) { free(in); return NULL; }
    ZSTD_outBuffer outb; outb.dst = out; outb.size = cap; outb.pos = 0;
    size_t ret = ZSTD_decompressStream(d, &outb, &inb);
    if (ZSTD_isError(ret)) { free(out); free(in); return NULL; }
    jint st[2]; st[0] = (jint)inb.pos; st[1] = (ret == 0) ? 1 : 0;
    env->SetIntArrayRegion(status, 0, 2, st);
    free(in);
    jbyteArray result = env->NewByteArray((jsize)outb.pos);
    if (result != NULL && outb.pos > 0) env->SetByteArrayRegion(result, 0, (jsize)outb.pos, (const jbyte*)out);
    free(out);
    return result;
}

JNIEXPORT void JNICALL ZSTD_JNI_FN(decompressStreamFree)(JNIEnv *env, jclass cls, jlong handle) {
    if (handle != 0) ZSTD_freeDCtx((ZSTD_DCtx*)(size_t)handle);
}

} // extern "C"
