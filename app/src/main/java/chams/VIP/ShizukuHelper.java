package chams.VIP;

import android.content.pm.PackageManager;

import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

public final class ShizukuHelper {
    public static final int REQUEST_CODE = 0x51;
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

    public static void request() {
        try {
            Shizuku.requestPermission(REQUEST_CODE);
        } catch (Throwable ignored) {
        }
    }

    public static int runShell(String cmd) {
        if (granted()) {
            try {
                Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
                m.setAccessible(true);
                Process p = (Process) m.invoke(null, new String[]{"sh", "-c", cmd}, null, null);
                int code = p.waitFor();
                p.destroy();
                return code;
            } catch (Throwable ignored) {
            }
        }
        if (rootOk()) {
            try {
                Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
                int code = p.waitFor();
                p.destroy();
                return code;
            } catch (Throwable ignored) {
            }
        }
        return -2;
    }

    public static String statusText() {
        try {
            if (!Shizuku.pingBinder()) {
                if (rootOk()) return "Acceso: root";
                return "Shizuku: no activo";
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                return "Shizuku: listo";
            }
            if (rootOk()) return "Acceso: root";
            return "Shizuku: sin permiso";
        } catch (Throwable t) {
            return rootOk() ? "Acceso: root" : "Shizuku: no instalado";
        }
    }
}
