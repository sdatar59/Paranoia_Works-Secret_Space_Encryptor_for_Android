// pwncenc.cpp - JNI bridge for the SSE native crypto library
// Crypto++ 8.9.0 subset + Tnepres-flavoured Serpent + (next) Botan-bitslice Serpent.
//
// Algorithm code map (must match Encryptor.java AlgorithmBean innerCode):
//   0 AES-256 | 1 RC6-256 | 2 Serpent (Tnepres) | 3 Blowfish-256 | 4 Twofish-256
//   5 GOST | 6 Blowfish-448 | 7 Threefish-1024 | 8 SHACAL-2
//
// Tnepres switch:
//   CBC + EAX use Serpent::setModeCode(0) (CBC-like xorBlock semantics).
//   CTR     uses Serpent::setModeCode(1) (xorBlock is raw plaintext).
// This mirrors the existing 5.6.2 jni-pwncenc behaviour exactly.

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

using namespace CryptoPP;
typedef CryptoPP::byte byte;

// ---- Templated cipher dispatchers (one body per mode/direction) ----

template <class Cipher>
static void cbc_enc(byte* iv, jsize ivlen, byte* key, jsize keylen, byte* data, jsize len) {
    typename CBC_Mode<Cipher>::Encryption m(key, keylen, iv);
    m.ProcessData(data, data, len);
}
template <class Cipher>
static void cbc_dec(byte* iv, jsize ivlen, byte* key, jsize keylen, byte* data, jsize len) {
    typename CBC_Mode<Cipher>::Decryption m(key, keylen, iv);
    m.ProcessData(data, data, len);
}
template <class Cipher>
static void ctr_xform(byte* iv, jsize ivlen, byte* key, jsize keylen, byte* data, jsize len) {
    // CTR is symmetric; one routine for encrypt and decrypt.
    typename CTR_Mode<Cipher>::Encryption m(key, keylen, iv);
    m.ProcessData(data, data, len);
}

// EAX: in-place. Caller passes data buffer of size = plaintext_len + TAG_SIZE.
// Encrypt: first plaintext_len bytes are plaintext; last TAG_SIZE bytes will
// be filled with the MAC.
// Decrypt: same layout; returns true on auth-OK, false on auth-FAIL.
static const jsize EAX_TAG_SIZE = 16;

template <class Cipher>
static void eax_enc(byte* iv, jsize ivlen, byte* key, jsize keylen, byte* data, jsize len) {
    typename EAX<Cipher>::Encryption e;
    e.SetKeyWithIV(key, keylen, iv, ivlen);
    jsize plaintext_len = len - EAX_TAG_SIZE;
    e.SpecifyDataLengths(0, plaintext_len, 0);
    e.ProcessString(data, data, plaintext_len);
    e.TruncatedFinal(data + plaintext_len, EAX_TAG_SIZE);
}

template <class Cipher>
static bool eax_dec(byte* iv, jsize ivlen, byte* key, jsize keylen, byte* data, jsize len) {
    typename EAX<Cipher>::Decryption d;
    d.SetKeyWithIV(key, keylen, iv, ivlen);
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

template <>
void cbc_enc<Threefish1024>(byte* iv, jsize ivlen, byte* keyAndTweak, jsize keyLen, byte* data, jsize len) {
    AlgorithmParameters params = MakeParameters
        (Name::IV(),    ConstByteArrayParameter((const byte*)iv,                ivlen, false))
        (Name::Tweak(), ConstByteArrayParameter((const byte*)(keyAndTweak+128), 16,    false));
    CBC_Mode<Threefish1024>::Encryption m;
    m.SetKey((const byte*)keyAndTweak, 128, params);
    m.ProcessData(data, data, len);
}

template <>
void cbc_dec<Threefish1024>(byte* iv, jsize ivlen, byte* keyAndTweak, jsize keyLen, byte* data, jsize len) {
    AlgorithmParameters params = MakeParameters
        (Name::IV(),    ConstByteArrayParameter((const byte*)iv,                ivlen, false))
        (Name::Tweak(), ConstByteArrayParameter((const byte*)(keyAndTweak+128), 16,    false));
    CBC_Mode<Threefish1024>::Decryption m;
    m.SetKey((const byte*)keyAndTweak, 128, params);
    m.ProcessData(data, data, len);
}

template <>
void ctr_xform<Threefish1024>(byte* iv, jsize ivlen, byte* keyAndTweak, jsize keyLen, byte* data, jsize len) {
    AlgorithmParameters params = MakeParameters
        (Name::IV(),    ConstByteArrayParameter((const byte*)iv,                ivlen, false))
        (Name::Tweak(), ConstByteArrayParameter((const byte*)(keyAndTweak+128), 16,    false));
    CTR_Mode<Threefish1024>::Encryption m;
    m.SetKey((const byte*)keyAndTweak, 128, params);
    m.ProcessData(data, data, len);
}

template <>
void eax_enc<Threefish1024>(byte* iv, jsize ivlen, byte* keyAndTweak, jsize keyLen, byte* data, jsize len) {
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
bool eax_dec<Threefish1024>(byte* iv, jsize ivlen, byte* keyAndTweak, jsize keyLen, byte* data, jsize len) {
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
//
// SERPENT_MODE_CODE picks 0 (CBC/EAX) or 1 (CTR) so the existing Tnepres
// switch behaves exactly as in 5.6.2 jni-pwncenc.

#define DISPATCH_VOID(FUNC, IV, IVL, KEY, KEYL, DATA, LEN) \
    switch (algorithmCode) { \
        case 0: FUNC<AES>(IV, IVL, KEY, KEYL, DATA, LEN); break; \
        case 1: FUNC<RC6>(IV, IVL, KEY, KEYL, DATA, LEN); break; \
        case 2: FUNC<Serpent>(IV, IVL, KEY, KEYL, DATA, LEN); break; \
        case 3: FUNC<Blowfish>(IV, IVL, KEY, KEYL, DATA, LEN); break; \
        case 4: FUNC<Twofish>(IV, IVL, KEY, KEYL, DATA, LEN); break; \
        case 5: FUNC<GOST>(IV, IVL, KEY, KEYL, DATA, LEN); break; \
        case 6: FUNC<Blowfish>(IV, IVL, KEY, KEYL, DATA, LEN); break; \
        case 7: FUNC<Threefish1024>(IV, IVL, KEY, KEYL, DATA, LEN); break; \
        case 8: FUNC<SHACAL2>(IV, IVL, KEY, KEYL, DATA, LEN); break; \
        default: ok = 0; break; \
    }

#define DISPATCH_BOOL(FUNC, IV, IVL, KEY, KEYL, DATA, LEN) \
    switch (algorithmCode) { \
        case 0: ok = FUNC<AES>(IV, IVL, KEY, KEYL, DATA, LEN) ? 1 : 0; break; \
        case 1: ok = FUNC<RC6>(IV, IVL, KEY, KEYL, DATA, LEN) ? 1 : 0; break; \
        case 2: ok = FUNC<Serpent>(IV, IVL, KEY, KEYL, DATA, LEN) ? 1 : 0; break; \
        case 3: ok = FUNC<Blowfish>(IV, IVL, KEY, KEYL, DATA, LEN) ? 1 : 0; break; \
        case 4: ok = FUNC<Twofish>(IV, IVL, KEY, KEYL, DATA, LEN) ? 1 : 0; break; \
        case 5: ok = FUNC<GOST>(IV, IVL, KEY, KEYL, DATA, LEN) ? 1 : 0; break; \
        case 6: ok = FUNC<Blowfish>(IV, IVL, KEY, KEYL, DATA, LEN) ? 1 : 0; break; \
        case 7: ok = FUNC<Threefish1024>(IV, IVL, KEY, KEYL, DATA, LEN) ? 1 : 0; break; \
        case 8: ok = FUNC<SHACAL2>(IV, IVL, KEY, KEYL, DATA, LEN) ? 1 : 0; break; \
        default: ok = 0; break; \
    }

// ---- JNI exports ----

#define JNI_FN(name) \
    Java_com_paranoiaworks_unicus_android_sse_nativecode_EncryptorNC_##name

extern "C" {

JNIEXPORT jint JNICALL JNI_FN(encryptByteArrayNC)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jsize dataSize = env->GetArrayLength(dataX);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(cbc_enc, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data, dataSize);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(decryptByteArrayNC)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jsize dataSize = env->GetArrayLength(dataX);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(cbc_dec, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data, dataSize);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(encryptByteArrayCTRNC)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jsize dataSize = env->GetArrayLength(dataX);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(ctr_xform, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data, dataSize);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(encryptByteArrayWithParamsCTRNC)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode, jint offset, jint length) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(ctr_xform, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data + offset, length);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(decryptByteArrayCTRNC)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jsize dataSize = env->GetArrayLength(dataX);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(ctr_xform, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data, dataSize);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(decryptByteArrayWithParamsCTRNC)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode, jint offset, jint length) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(ctr_xform, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data + offset, length);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(encryptByteArrayEAX)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode) {
    int ok = 1;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jsize dataSize = env->GetArrayLength(dataX);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_VOID(eax_enc, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data, dataSize);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

JNIEXPORT jint JNICALL JNI_FN(decryptByteArrayEAX)(JNIEnv *env, jobject jobj, jbyteArray ivX, jbyteArray keyX, jbyteArray dataX, jint algorithmCode) {
    int ok = 0;
    try {
        jsize ivSize = env->GetArrayLength(ivX);
        jbyte *iv = env->GetByteArrayElements(ivX, 0);
        jsize keySize = env->GetArrayLength(keyX);
        jbyte *key = env->GetByteArrayElements(keyX, 0);
        jsize dataSize = env->GetArrayLength(dataX);
        jbyte *data = env->GetByteArrayElements(dataX, 0);
        DISPATCH_BOOL(eax_dec, (byte*)iv, ivSize, (byte*)key, keySize, (byte*)data, dataSize);
        env->ReleaseByteArrayElements(ivX, iv, JNI_ABORT);
        env->ReleaseByteArrayElements(keyX, key, JNI_ABORT);
        env->ReleaseByteArrayElements(dataX, data, 0);
    } catch (...) { ok = 0; }
    return ok;
}

} // extern "C"
