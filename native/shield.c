/* chams vip native shield: verifies the dex mirror packed inside this ELF,
 * holds obfuscated strings, no libc dependency. */
typedef unsigned char u8;
typedef unsigned int u32;
typedef unsigned long long u64;
typedef int jint;
typedef unsigned char jboolean;
typedef signed char jbyte;

void *memcpy(void *d, const void *s, unsigned long n) {
    u8 *a = (u8 *)d;
    const u8 *b = (const u8 *)s;
    while (n--) *a++ = *b++;
    return d;
}

void *memset(void *d, int c, unsigned long n) {
    u8 *a = (u8 *)d;
    while (n--) *a++ = (u8)c;
    return d;
}

/* ---------- sha256 ---------- */
static const u32 K[64] = {
    0x428a2f98,0x71374491,0xb5c0fbcf,0xe9b5dba5,0x3956c25b,0x59f111f1,0x923f82a4,0xab1c5ed5,
    0xd807aa98,0x12835b01,0x243185be,0x550c7dc3,0x72be5d74,0x80deb1fe,0x9bdc06a7,0xc19bf174,
    0xe49b69c1,0xefbe4786,0x0fc19dc6,0x240ca1cc,0x2de92c6f,0x4a7484aa,0x5cb0a9dc,0x76f988da,
    0x983e5152,0xa831c66d,0xb00327c8,0xbf597fc7,0xc6e00bf3,0xd5a79147,0x06ca6351,0x14292967,
    0x27b70a85,0x2e1b2138,0x4d2c6dfc,0x53380d13,0x650a7354,0x766a0abb,0x81c2c92e,0x92722c85,
    0xa2bfe8a1,0xa81a664b,0xc24b8b70,0xc76c51a3,0xd192e819,0xd6990624,0xf40e3585,0x106aa070,
    0x19a4c116,0x1e376c08,0x2748774c,0x34b0bcb5,0x391c0cb3,0x4ed8aa4a,0x5b9cca4f,0x682e6ff3,
    0x748f82ee,0x78a5636f,0x84c87814,0x8cc70208,0x90befffa,0xa4506ceb,0xbef9a3f7,0xc67178f2
};

static u32 ror(u32 x, u32 n) { return (x >> n) | (x << (32 - n)); }

static void sha256_block(u32 h[8], const u8 *p) {
    u32 w[64];
    int i;
    for (i = 0; i < 16; i++) {
        w[i] = ((u32)p[i * 4] << 24) | ((u32)p[i * 4 + 1] << 16) | ((u32)p[i * 4 + 2] << 8) | p[i * 4 + 3];
    }
    for (i = 16; i < 64; i++) {
        u32 s0 = ror(w[i - 15], 7) ^ ror(w[i - 15], 18) ^ (w[i - 15] >> 3);
        u32 s1 = ror(w[i - 2], 17) ^ ror(w[i - 2], 19) ^ (w[i - 2] >> 10);
        w[i] = w[i - 16] + s0 + w[i - 7] + s1;
    }
    u32 a = h[0], b = h[1], c = h[2], d = h[3], e = h[4], f = h[5], g = h[6], hh = h[7];
    for (i = 0; i < 64; i++) {
        u32 S1 = ror(e, 6) ^ ror(e, 11) ^ ror(e, 25);
        u32 ch = (e & f) ^ (~e & g);
        u32 t1 = hh + S1 + ch + K[i] + w[i];
        u32 S0 = ror(a, 2) ^ ror(a, 13) ^ ror(a, 22);
        u32 mj = (a & b) ^ (a & c) ^ (b & c);
        u32 t2 = S0 + mj;
        hh = g; g = f; f = e; e = d + t1;
        d = c; c = b; b = a; a = t1 + t2;
    }
    h[0] += a; h[1] += b; h[2] += c; h[3] += d;
    h[4] += e; h[5] += f; h[6] += g; h[7] += hh;
}

static void sha256(const u8 *data, u32 len, u8 out[32]) {
    u32 h[8] = {
        0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a,
        0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19
    };
    u8 blk[64];
    u32 off = 0;
    while (len - off >= 64) {
        sha256_block(h, data + off);
        off += 64;
    }
    u32 rem = len - off;
    memset(blk, 0, 64);
    memcpy(blk, data + off, rem);
    blk[rem] = 0x80;
    if (rem >= 56) {
        sha256_block(h, blk);
        memset(blk, 0, 64);
    }
    u64 bits = (u64)len * 8ULL;
    int i;
    for (i = 0; i < 8; i++) blk[63 - i] = (u8)(bits >> (i * 8));
    sha256_block(h, blk);
    for (i = 0; i < 8; i++) {
        out[i * 4] = (u8)(h[i] >> 24);
        out[i * 4 + 1] = (u8)(h[i] >> 16);
        out[i * 4 + 2] = (u8)(h[i] >> 8);
        out[i * 4 + 3] = (u8)h[i];
    }
}

/* ---------- stream cipher ---------- */
static u64 next64(u64 *st) {
    u64 x = *st;
    x ^= x >> 12;
    x ^= x << 25;
    x ^= x >> 27;
    *st = x;
    return x * 2685821657736338717ULL;
}

static void unshield(u8 *buf, u32 len) {
    u64 st = 0x7d3a91c4e2b85f61ULL;
    st ^= 0x1f4c8a2d9e6037b5ULL;
    u32 i, k;
    for (i = 0; i < len; i += 8) {
        u64 v = next64(&st);
        for (k = 0; k < 8 && (i + k) < len; k++) {
            buf[i + k] ^= (u8)(v >> (k * 8));
        }
    }
}

/* ---------- obfuscated strings ---------- */
#include "shield_gen.h"

static void reveal(const volatile u8 *src, int n, const volatile u8 *key, char *out) {
    int i;
    for (i = 0; i < n; i++) out[i] = (char)(src[i] ^ key[i & 15]);
    out[n] = 0;
}

static void get_str(int id, char *out) {
    if (id == 0) reveal(M_S0, LEN0, K0, out);
    else if (id == 1) reveal(M_S1, LEN1, K1, out);
    else reveal(M_S2, LEN2, K2, out);
}

/* ---------- jni ---------- */
static void **jtbl(void *env) { return *(void ***)env; }

__attribute__((visibility("default")))
void *Java_chams_VIP_ChamsApp_s(void *env, void *cls, jint id) {
    (void)cls;
    char buf[128];
    if (id < 0 || id > 2) return 0;
    get_str(id, buf);
    void **t = jtbl(env);
    void *(*NewStringUTF)(void *, const char *) = (void *(*)(void *, const char *))t[167];
    return NewStringUTF(env, buf);
}

/* decrypts the packed dex out of the lib (placed before the footer) */
__attribute__((visibility("default")))
void *Java_chams_VIP_ChamsApp_realDex(void *env, void *cls, jbyte *larr) {
    (void)cls;
    void **t = jtbl(env);
    jint (*GetArrayLength)(void *, void *) = (jint (*)(void *, void *))t[171];
    jbyte *(*GetByteArrayElements)(void *, void *, jboolean *) = (jbyte *(*)(void *, void *, jboolean *))t[184];
    void (*ReleaseByteArrayElements)(void *, void *, jbyte *, jint) = (void (*)(void *, void *, jbyte *, jint))t[192];
    void *(*NewByteArray)(void *, jint) = (void *(*)(void *, jint))t[176];
    void (*SetByteArrayRegion)(void *, void *, jint, jint, jbyte *) = (void (*)(void *, void *, jint, jint, jbyte *))t[208];

    if (!larr) return 0;
    jint llen = GetArrayLength(env, larr);
    if (llen <= 24) return 0;
    u8 *lib = (u8 *)GetByteArrayElements(env, larr, 0);
    if (!lib) return 0;

    void *out = 0;
    static const char magic[16] = "CHAMS_SHIELD_V24";
    int i, m = 1;
    for (i = 0; i < 16; i++) {
        if (lib[llen - 16 + i] != (u8)magic[i]) { m = 0; break; }
    }
    if (m) {
        u64 encLen = 0;
        for (i = 0; i < 8; i++) encLen |= ((u64)lib[llen - 24 + i]) << (i * 8);
        if (encLen > 112 && encLen <= (u64)(llen - 24) && encLen <= 8ULL * 1024 * 1024) {
            static u8 work[8 * 1024 * 1024];
            u8 *enc = lib + llen - 24 - (u32)encLen;
            memcpy(work, enc, (u32)encLen);
            unshield(work, (u32)encLen);
            if (work[0] == 'd' && work[1] == 'e' && work[2] == 'x' && work[3] == '\n') {
                void *arr = NewByteArray(env, (jint)encLen);
                if (arr) {
                    SetByteArrayRegion(env, arr, 0, (jint)encLen, (jbyte *)work);
                    out = arr;
                }
            }
        }
    }
    ReleaseByteArrayElements(env, larr, (jbyte *)lib, 2);
    return out;
}
