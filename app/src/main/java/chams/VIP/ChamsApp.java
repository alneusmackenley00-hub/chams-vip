package chams.VIP;

import android.app.Application;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.os.Process;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.security.MessageDigest;

public class ChamsApp extends Application {
    static {
        System.loadLibrary("chams");
    }

    public static native String s(int id);

    public static native byte[] realDex(byte[] lib);

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        boolean ok = false;
        try {
            String cert = s(0);
            if (certOk(base, cert)) {
                byte[] lib = readLib(base);
                if (lib != null) {
                    byte[] dex = realDex(lib);
                    if (dex != null && dex.length > 112) {
                        ClassLoader baseCl = base.getClassLoader();
                        ClassLoader cl = buildLoader(base, dex);
                        boolean injected = false;
                        try {
                            injectDex(baseCl, cl);
                            injected = true;
                        } catch (Throwable ignored) {
                        }
                        boolean attached = false;
                        try {
                            attachLoadedApk(cl);
                            attached = true;
                        } catch (Throwable ignored) {
                        }
                        ClassLoader found = null;
                        if (injected) {
                            try {
                                Class.forName("chams.VIP.Guard", false, baseCl);
                                found = baseCl;
                            } catch (Throwable ignored) {
                            }
                        }
                        if (found == null) {
                            try {
                                cl.loadClass("chams.VIP.Guard");
                                found = cl;
                            } catch (Throwable ignored) {
                            }
                        }
                        if (found != null && ((found == baseCl && injected) || attached)) {
                            Class<?> guard = Class.forName("chams.VIP.Guard", true, found);
                            Object res = guard.getMethod("check", Context.class).invoke(null, new Object[]{this});
                            ok = Boolean.TRUE.equals(res);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (!ok) {
            Process.killProcess(Process.myPid());
            System.exit(0);
        }
    }

    private static byte[] readStream(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        return bos.toByteArray();
    }

    private static byte[] readLib(Context ctx) throws Exception {
        File f = new File(ctx.getApplicationInfo().nativeLibraryDir, "libchams.so");
        if (!f.exists()) return null;
        return readStream(new FileInputStream(f));
    }

    private static boolean certOk(Context ctx, String cert) throws Exception {
        if (cert == null) return false;
        PackageManager pm = ctx.getPackageManager();
        PackageInfo pi = pm.getPackageInfo(ctx.getPackageName(), PackageManager.GET_SIGNATURES);
        Signature[] sigs = pi.signatures;
        if (sigs == null || sigs.length == 0) return false;
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        for (Signature sig : sigs) {
            byte[] d = md.digest(sig.toByteArray());
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b & 0xff));
            if (sb.toString().equalsIgnoreCase(cert)) return true;
        }
        return false;
    }

    private static ClassLoader buildLoader(Context ctx, byte[] dex) throws Exception {
        ClassLoader parent = ctx.getClassLoader();
        Throwable first = null;
        try {
            File dir = ctx.getCodeCacheDir();
            File out = new File(dir, "chams-core.dex");
            FileOutputStream fos = new FileOutputStream(out);
            fos.write(dex);
            fos.close();
            return (ClassLoader) Class.forName("dalvik.system.DexClassLoader")
                    .getConstructor(String.class, String.class, String.class, ClassLoader.class)
                    .newInstance(out.getAbsolutePath(), dir.getAbsolutePath(), null, parent);
        } catch (Throwable t) {
            first = t;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            ByteBuffer buf = ByteBuffer.allocateDirect(dex.length);
            buf.put(dex);
            buf.position(0);
            return (ClassLoader) Class.forName("dalvik.system.InMemoryDexClassLoader")
                    .getConstructor(ByteBuffer.class, ClassLoader.class)
                    .newInstance(buf, parent);
        }
        if (first instanceof Exception) throw (Exception) first;
        throw new IllegalStateException("loader");
    }

    private static Field findField(Class<?> cls, String name) throws Exception {
        while (cls != null) {
            try {
                Field f = cls.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                cls = cls.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Object getPathList(ClassLoader loader) throws Exception {
        try {
            return findField(loader.getClass(), "pathList").get(loader);
        } catch (NoSuchFieldException e) {
            Class<?> c = loader.getClass();
            while (c != null) {
                for (Field f : c.getDeclaredFields()) {
                    if (!f.getType().isPrimitive() && f.getType().getName().startsWith("dalvik.system.DexPathList")) {
                        f.setAccessible(true);
                        return f.get(loader);
                    }
                }
                c = c.getSuperclass();
            }
            throw e;
        }
    }

    private static Object[] getElements(Object pathList) throws Exception {
        try {
            Field f = findField(pathList.getClass(), "dexElements");
            return (Object[]) f.get(pathList);
        } catch (NoSuchFieldException e) {
            Class<?> c = pathList.getClass();
            while (c != null) {
                for (Field f : c.getDeclaredFields()) {
                    Class<?> t = f.getType();
                    if (t.isArray() && !t.getComponentType().isPrimitive()) {
                        String n = t.getComponentType().getName();
                        if (n.contains("DexPathList$Element") || n.contains("Element")) {
                            f.setAccessible(true);
                            return (Object[]) f.get(pathList);
                        }
                    }
                }
                c = c.getSuperclass();
            }
            throw e;
        }
    }

    private static void injectDex(ClassLoader base, ClassLoader dexLoader) throws Exception {
        Object basePathList = getPathList(base);
        Object dexPathList = getPathList(dexLoader);
        Object[] baseElements = getElements(basePathList);
        Object[] dexElements = getElements(dexPathList);
        if (baseElements == null || dexElements == null || dexElements.length == 0) {
            throw new IllegalStateException("empty");
        }
        Object[] combined = (Object[]) Array.newInstance(
                baseElements.getClass().getComponentType(), baseElements.length + dexElements.length);
        System.arraycopy(baseElements, 0, combined, 0, baseElements.length);
        System.arraycopy(dexElements, 0, combined, baseElements.length, dexElements.length);
        Field f = findField(basePathList.getClass(), "dexElements");
        f.set(basePathList, combined);
    }

    private static void attachLoadedApk(ClassLoader cl) throws Exception {
        Class<?> at = Class.forName("android.app.ActivityThread");
        Object thread = at.getMethod("currentActivityThread").invoke(null);
        if (thread == null) throw new IllegalStateException("thread");
        Object bound = findField(thread.getClass(), "mBoundApplication").get(thread);
        if (bound == null) throw new IllegalStateException("bound");
        Object info = findField(bound.getClass(), "info").get(bound);
        if (info == null) throw new IllegalStateException("info");
        findField(info.getClass(), "mClassLoader").set(info, cl);
        try {
            findField(info.getClass(), "mDefaultClassLoader").set(info, cl);
        } catch (Throwable ignored) {
        }
    }
}
