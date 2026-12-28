package chams.VIP;

import android.app.Application;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class ChamsApp extends Application {
    private static final String CERT_SHA256 = "6f66dc076667465fe5ff5d1183d9597b1a9473da426da64d5e1b0e110cefc3e5";
    private static final byte[] KEY = new byte[]{
            67, 72, 65, 77, 83, 45, 86, 73, 80, 45, 68, 69, 88, 45, 83, 72,
            73, 69, 76, 68, 45, 50, 48, 50, 54, 45, 75, 57, 88, 52, 81, 33
    };

    @Override
    public void onCreate() {
        super.onCreate();
        if (!integrityOk(this) || fridaDetected()) {
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(0);
        }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        return bos.toByteArray();
    }

    private static String sha256(byte[] data) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] d = md.digest(data);
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b & 0xFF));
        return sb.toString();
    }

    private static boolean integrityOk(Context ctx) {
        try {
            PackageManager pm = ctx.getPackageManager();
            PackageInfo pi = pm.getPackageInfo(ctx.getPackageName(), PackageManager.GET_SIGNATURES);
            Signature[] sigs = pi.signatures;
            if (sigs == null || sigs.length == 0) return false;
            boolean certOk = false;
            for (Signature s : sigs) {
                if (CERT_SHA256.equalsIgnoreCase(sha256(s.toByteArray()))) certOk = true;
            }
            if (!certOk) return false;

            ZipFile zip = new ZipFile(ctx.getApplicationInfo().sourceDir);
            ZipEntry dexEntry = zip.getEntry("classes.dex");
            if (dexEntry == null) {
                zip.close();
                return false;
            }
            byte[] dex = readAll(zip.getInputStream(dexEntry));
            byte[] enc = null;
            ZipEntry libEntry = zip.getEntry("lib/arm64-v8a/libchams.so");
            if (libEntry == null) libEntry = zip.getEntry("lib/armeabi-v7a/libchams.so");
            if (libEntry != null) {
                enc = readAll(zip.getInputStream(libEntry));
            }
            zip.close();
            if (enc == null) {
                File f = new File(ctx.getApplicationInfo().nativeLibraryDir, "libchams.so");
                if (f.exists()) enc = readAll(new FileInputStream(f));
            }
            if (enc == null) return false;
            for (int i = 0; i < enc.length; i++) {
                enc[i] = (byte) (enc[i] ^ KEY[i % KEY.length]);
            }
            return sha256(dex).equals(sha256(enc));
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean fridaDetected() {
        try {
            File maps = new File("/proc/self/maps");
            if (maps.exists()) {
                String s = new String(readAll(new FileInputStream(maps))).toLowerCase();
                if (s.contains("frida") || s.contains("gum-js-loop") || s.contains("linjector")
                        || s.contains("libgadget") || s.contains("re.frida.server")) {
                    return true;
                }
            }
            File tasks = new File("/proc/self/task");
            File[] list = tasks.listFiles();
            if (list != null) {
                for (File t : list) {
                    File comm = new File(t, "comm");
                    if (comm.exists()) {
                        String c = new String(readAll(new FileInputStream(comm))).trim();
                        if (c.contains("frida") || c.contains("gum-js-loop")) return true;
                    }
                }
            }
            int[] ports = {27042, 27043};
            for (int port : ports) {
                Socket sock = new Socket();
                try {
                    sock.connect(new InetSocketAddress("127.0.0.1", port), 40);
                    sock.close();
                    return true;
                } catch (Throwable ignored) {
                    try {
                        sock.close();
                    } catch (Throwable ignored2) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean isVpnActive(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network active = cm.getActiveNetwork();
                if (active != null) {
                    NetworkCapabilities nc = cm.getNetworkCapabilities(active);
                    if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
                }
                NetworkInfo ni = cm.getActiveNetworkInfo();
                if (ni != null && ni.getType() == ConnectivityManager.TYPE_VPN) return true;
            }
            Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            if (ifs != null) {
                for (NetworkInterface ni : Collections.list(ifs)) {
                    String name = ni.getName().toLowerCase();
                    if (name.startsWith("tun") || name.startsWith("ppp") || name.startsWith("wg") || name.contains("vpn")) {
                        if (ni.isUp()) return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
