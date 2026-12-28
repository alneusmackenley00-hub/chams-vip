package chams.VIP;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

public final class ShizukuHelper {
    public static final int REQUEST_CODE = 0x51;
    private static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";
    private static Boolean rootCache;

    private ShizukuHelper() {
    }

    public static boolean ping() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean granted() {
        try {
            return ping() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean installed(Context c) {
        try {
            c.getPackageManager().getPackageInfo(SHIZUKU_PKG, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean rootOk() {
        if (rootCache == null) {
            try {
                Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "id"});
                rootCache = p.waitFor() == 0;
                p.destroy();
            } catch (Throwable t) {
                rootCache = false;
            }
        }
        return rootCache;
    }

    public static boolean ready() {
        return granted() || rootOk();
    }

    public static boolean request() {
        try {
            if (granted()) return true;
            if (!ping()) return false;
            Shizuku.requestPermission(REQUEST_CODE);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Process openShizuku(String cmd) throws Exception {
        Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
        m.setAccessible(true);
        return (Process) m.invoke(null, new String[]{"/system/bin/sh", "-c", cmd}, null, null);
    }

    private static Process openRoot(String cmd) throws Exception {
        return Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
    }

    private static Process open(String cmd) throws Exception {
        if (granted()) {
            try {
                return openShizuku(cmd);
            } catch (Throwable t) {
                if (!rootOk()) return null;
            }
        }
        if (rootOk()) {
            return openRoot(cmd);
        }
        return null;
    }

    private static void closeQuietly(java.io.Closeable c) {
        try {
            if (c != null) c.close();
        } catch (Throwable ignored) {
        }
    }

    public static int runShell(String cmd) {
        Process p = null;
        try {
            p = open(cmd);
            if (p == null) return -2;
            closeQuietly(p.getOutputStream());
            int code = p.waitFor();
            p.destroy();
            return code;
        } catch (Throwable t) {
            if (p != null) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
            }
            return -1;
        }
    }

    public static int writeAsset(Context ctx, String asset, String dest) {
        String cmd = "/system/bin/mkdir -p '" + parent(dest) + "'"
                + " && /system/bin/rm -f '" + dest + "'"
                + " && /system/bin/cat > '" + dest + "'"
                + " && /system/bin/chmod 644 '" + dest + "'";
        if (granted()) {
            int c = writeAssetWith(ctx, asset, cmd, true);
            if (c == 0) return 0;
            if (!rootOk()) return c;
        }
        if (rootOk()) {
            return writeAssetWith(ctx, asset, cmd, false);
        }
        return -2;
    }

    private static int writeAssetWith(Context ctx, String asset, String cmd, boolean shizuku) {
        Process p = null;
        InputStream in = null;
        OutputStream os = null;
        try {
            p = shizuku ? openShizuku(cmd) : openRoot(cmd);
            os = p.getOutputStream();
            in = ctx.getAssets().open(asset);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                os.write(buf, 0, n);
            }
            os.flush();
            closeQuietly(os);
            closeQuietly(in);
            return p.waitFor();
        } catch (Throwable t) {
            return -1;
        } finally {
            closeQuietly(in);
            closeQuietly(os);
            if (p != null) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public static int writeBytes(Context ctx, byte[] data, String dest) {
        String cmd = "/system/bin/mkdir -p '" + parent(dest) + "'"
                + " && /system/bin/rm -f '" + dest + "'"
                + " && /system/bin/cat > '" + dest + "'"
                + " && /system/bin/chmod 644 '" + dest + "'";
        if (granted()) {
            int c = writeBytesWith(ctx, data, cmd, true);
            if (c == 0) return 0;
            if (!rootOk()) return c;
        }
        if (rootOk()) {
            return writeBytesWith(ctx, data, cmd, false);
        }
        return -2;
    }

    private static int writeBytesWith(Context ctx, byte[] data, String cmd, boolean shizuku) {
        Process p = null;
        OutputStream os = null;
        try {
            p = shizuku ? openShizuku(cmd) : openRoot(cmd);
            os = p.getOutputStream();
            os.write(data);
            os.flush();
            closeQuietly(os);
            return p.waitFor();
        } catch (Throwable t) {
            return -1;
        } finally {
            closeQuietly(os);
            if (p != null) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public static void boost() {
        try {
            runShell("/system/bin/am kill-all");
            runShell("/system/bin/pm trim-caches 999G");
            runShell("/system/bin/sync; /system/bin/echo 3 > /proc/sys/vm/drop_caches 2>/dev/null");
        } catch (Throwable ignored) {
        }
    }

    private static String parent(String path) {
        int i = path.lastIndexOf('/');
        return i > 0 ? path.substring(0, i) : "/";
    }

    public static String statusText(Context c) {
        try {
            if (!ping()) {
                if (rootOk()) return "Acceso: root";
                if (installed(c)) return "Shizuku: no iniciado";
                return "Shizuku: no instalado";
            }
            if (granted()) return "Shizuku: listo";
            if (rootOk()) return "Acceso: root";
            return "Shizuku: sin permiso";
        } catch (Throwable t) {
            return rootOk() ? "Acceso: root" : "Shizuku: no instalado";
        }
    }
}
