package chams.VIP;

import android.content.Context;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.Inflater;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

public final class SecureZip {
    public static final String PASSWORD = Native.str(1);

    private static final class Entry {
        String name;
        int method;
        long crc;
        int csize;
        long usize;
        byte[] data;
    }

    private SecureZip() {
    }

    public static int extract(Context ctx, String zipAsset, String optionalDir, String bundlesDir, String modShader) {
        try {
            byte[] plain;
            InputStream in = ctx.getAssets().open(zipAsset);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            List<Entry> entries = readEntries(bos.toByteArray(), PASSWORD.toCharArray());
            for (Entry e : entries) {
                if (e.name.endsWith("/")) continue;
                String dest = null;
                if (e.name.equals("android/fileinfo")) {
                    dest = optionalDir + "/fileinfo";
                } else if (e.name.equals("android/gameassetbundles/" + modShader)) {
                    dest = bundlesDir + "/" + modShader;
                }
                if (dest == null) continue;
                int c = ShizukuHelper.writeBytes(ctx, e.data, dest);
                if (c != 0) return c;
            }
            return 0;
        } catch (Throwable t) {
            return -3;
        }
    }

    private static List<Entry> readEntries(byte[] zip, char[] password) throws Exception {
        List<Entry> out = new ArrayList<Entry>();
        int pos = 0;
        int len = zip.length;
        while (pos + 30 <= len && u32(zip, pos) == 0x04034b50L) {
            int flags = u16(zip, pos + 6);
            int method = u16(zip, pos + 8);
            long crc = u32(zip, pos + 14);
            int csize = (int) u32(zip, pos + 18);
            long usize = u32(zip, pos + 22);
            int nameLen = u16(zip, pos + 26);
            int extraLen = u16(zip, pos + 28);
            int dataStart = pos + 30 + nameLen + extraLen;
            String name = new String(zip, pos + 30, nameLen, "UTF-8");
            byte[] extra = new byte[extraLen];
            System.arraycopy(zip, pos + 30 + nameLen, extra, 0, extraLen);
            byte[] body = new byte[csize];
            System.arraycopy(zip, dataStart, body, 0, csize);
            pos = dataStart + csize;

            Entry e = new Entry();
            e.name = name;
            e.crc = crc;
            e.usize = usize;
            if (method == 99) {
                int aesVer = -1;
                int strength = 0;
                int realMethod = 8;
                int ep = 0;
                while (ep + 4 <= extraLen) {
                    int id = u16(extra, ep);
                    int sz = u16(extra, ep + 2);
                    if (id == 0x9901 && sz >= 7 && ep + 4 + 7 <= extraLen) {
                        aesVer = u16(extra, ep + 4);
                        strength = extra[ep + 8] & 0xFF;
                        realMethod = u16(extra, ep + 9);
                        break;
                    }
                    ep += 4 + sz;
                }
                if (aesVer < 0 || strength < 1 || strength > 3) return out;
                int saltLen = strength == 1 ? 8 : (strength == 2 ? 12 : 16);
                int keyLen = strength == 1 ? 16 : (strength == 2 ? 24 : 32);
                if (body.length < saltLen + 2 + 10) return out;
                byte[] salt = new byte[saltLen];
                System.arraycopy(body, 0, salt, 0, saltLen);
                byte[] verifier = new byte[]{body[saltLen], body[saltLen + 1]};
                int cipherLen = body.length - saltLen - 2 - 10;
                byte[] cipherText = new byte[cipherLen];
                System.arraycopy(body, saltLen + 2, cipherText, 0, cipherLen);
                byte[] authCode = new byte[10];
                System.arraycopy(body, body.length - 10, authCode, 0, 10);

                PBEKeySpec spec = new PBEKeySpec(password, salt, 1000, (keyLen * 2 + 2) * 8);
                SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1");
                byte[] derived = skf.generateSecret(spec).getEncoded();
                if ((derived[keyLen * 2] & 0xFF) != (verifier[0] & 0xFF)
                        || (derived[keyLen * 2 + 1] & 0xFF) != (verifier[1] & 0xFF)) {
                    throw new SecurityException("wrong password");
                }
                byte[] encKey = new byte[keyLen];
                byte[] authKey = new byte[keyLen];
                System.arraycopy(derived, 0, encKey, 0, keyLen);
                System.arraycopy(derived, keyLen, authKey, 0, keyLen);

                Mac mac = Mac.getInstance("HmacSHA1");
                mac.init(new SecretKeySpec(authKey, "HmacSHA1"));
                byte[] h = mac.doFinal(cipherText);
                for (int i = 0; i < 10; i++) {
                    if (h[i] != authCode[i]) throw new SecurityException("bad auth");
                }

                byte[] plain = aesCtr(encKey, cipherText);
                if (realMethod == 8) {
                    plain = inflate(plain, usize);
                }
                CRC32 crc32 = new CRC32();
                crc32.update(plain);
                if (crc32.getValue() != crc) throw new SecurityException("bad crc");
                e.data = plain;
                out.add(e);
            }
        }
        return out;
    }

    private static byte[] aesCtr(byte[] key, byte[] data) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/ECB/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"));
        byte[] out = new byte[data.length];
        byte[] counter = new byte[16];
        byte[] ks = new byte[16];
        long block = 0;
        int off = 0;
        while (off < data.length) {
            block++;
            for (int i = 0; i < 8; i++) counter[i] = (byte) ((block >>> (8 * i)) & 0xFF);
            for (int i = 8; i < 16; i++) counter[i] = 0;
            cipher.doFinal(counter, 0, 16, ks, 0);
            int n = Math.min(16, data.length - off);
            for (int i = 0; i < n; i++) out[off + i] = (byte) (data[off + i] ^ ks[i]);
            off += n;
        }
        return out;
    }

    private static byte[] inflate(byte[] input, long expected) throws Exception {
        Inflater inf = new Inflater(true);
        inf.setInput(input);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        while (!inf.finished()) {
            int n = inf.inflate(buf);
            if (n > 0) {
                bos.write(buf, 0, n);
            } else if (inf.needsInput() || inf.needsDictionary()) {
                break;
            }
        }
        inf.end();
        return bos.toByteArray();
    }

    private static int u16(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8);
    }

    private static long u32(byte[] b, int o) {
        return (b[o] & 0xFFL) | ((b[o + 1] & 0xFFL) << 8) | ((b[o + 2] & 0xFFL) << 16) | ((b[o + 3] & 0xFFL) << 24);
    }
}
