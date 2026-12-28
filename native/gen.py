#!/usr/bin/env python3
import os, sys
STRS = [
    "6f66dc076667465fe5ff5d1183d9597b1a9473da426da64d5e1b0e110cefc3e5",
    "NECK",
    "https://chamsvip-af289-default-rtdb.firebaseio.com",
]
here = os.path.dirname(os.path.abspath(__file__))
rnd = os.urandom
key = rnd(16)
assert key != b"\0" * 16
out = ["/* auto-generated, do not edit */\n"]
for i, s in enumerate(STRS):
    b = s.encode()
    k = rnd(16)
    # avoid plaintext remnants
    while any(bytes([b[j] ^ k[j & 15]]) == b[max(0, j - 1):j + 1] for j in range(len(b))):
        k = rnd(16)
    enc = bytes(b[j] ^ k[j & 15] for j in range(len(b)))
    out.append("static const volatile u8 K%d[16] = {%s};\n" % (i, ",".join(str(x) for x in k)))
    out.append("static const volatile u8 M_S%d[%d] = {%s};\n" % (i, len(enc), ",".join(str(x) for x in enc)))
    out.append("#define LEN%d %d\n" % (i, len(b)))
open(os.path.join(here, "shield_gen.h"), "w").write("".join(out))
