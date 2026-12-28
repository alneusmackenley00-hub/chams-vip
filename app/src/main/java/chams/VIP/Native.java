package chams.VIP;

public final class Native {
    static {
        System.loadLibrary("chams");
    }

    private Native() {
    }

    public static native String str(int id);

    public static native boolean dexOk(byte[] dex, byte[] lib);
}
