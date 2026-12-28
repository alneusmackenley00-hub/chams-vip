package chams.VIP;

import android.content.Context;
import android.provider.Settings;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public final class License {
    public static final String DB = ChamsApp.s(2);

    public interface Callback {
        void onResult(boolean ok, String message, long expiresAt);
    }

    private License() {
    }

    public static String deviceId(Context c) {
        try {
            String id = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ANDROID_ID);
            return id == null ? "unknown" : id;
        } catch (Throwable t) {
            return "unknown";
        }
    }

    private static String request(String method, String path, String body) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(DB + "/" + path + ".json");
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod(method);
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("Content-Type", "application/json");
            if (body != null) {
                conn.setDoOutput(true);
                OutputStream os = conn.getOutputStream();
                os.write(body.getBytes("UTF-8"));
                os.close();
            }
            int code = conn.getResponseCode();
            InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            if (is == null) {
                return null;
            }
            BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            if (code < 200 || code >= 300) {
                return null;
            }
            return sb.toString();
        } catch (Throwable t) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    public static void check(final Context ctx, final String key, final Callback cb) {
        final Context app = ctx.getApplicationContext();
        new Thread(new Runnable() {
            public void run() {
                try {
                    if (Guard.isVpnActive(app)) {
                        cb.onResult(false, "Desactiva la VPN para usar CHAMS VIP", 0);
                        return;
                    }
                    String raw = request("GET", "codigos/" + key, null);
                    if (raw == null) {
                        cb.onResult(false, "Error de conexion", 0);
                        return;
                    }
                    if ("null".equals(raw.trim())) {
                        cb.onResult(false, "key invalido", 0);
                        return;
                    }
                    JSONObject o = new JSONObject(raw);
                    if (o.optBoolean("baneado", false)) {
                        cb.onResult(false, "Este key fue baneado", 0);
                        return;
                    }
                    long created = o.optLong("fechaCreacion", 0L);
                    long days = o.optLong("diasDuracion", 0L);
                    long expires = created + days * 86400000L;
                    if (System.currentTimeMillis() > expires) {
                        cb.onResult(false, "Esta key ya vencio", 0);
                        return;
                    }
                    String dev = deviceId(app);
                    JSONObject devs = o.optJSONObject("dispositivos");
                    java.util.List<String> bound = new java.util.ArrayList<String>();
                    if (devs != null) {
                        java.util.Iterator<String> it = devs.keys();
                        while (it.hasNext()) {
                            String id = it.next();
                            if (devs.optBoolean(id, false)) bound.add(id);
                        }
                    }
                    // Device limit chosen by the admin in the panel:
                    //  maxDispositivos > 0  -> key accepts at most N devices (0 or missing = unlimited).
                    //  With a limit set, the key is also locked to the listed devices.
                    int maxDev = o.optInt("maxDispositivos", 0);
                    if (maxDev > 0) {
                        if (!bound.contains(dev)) {
                            if (!bound.isEmpty()) {
                                cb.onResult(false, "Key ligada a otro dispositivo. Pide al admin que libere tu device.", 0);
                                return;
                            }
                            if (bound.size() >= maxDev) {
                                cb.onResult(false, "Esta key ya llego a su limite de " + maxDev + " device(s).", 0);
                                return;
                            }
                        }
                    }
                    if (!bound.contains(dev)) {
                        request("PUT", "codigos/" + key + "/dispositivos/" + dev, "true");
                        request("PATCH", "codigos/" + key, "{\"totalDispositivos\":" + (bound.size() + 1) + "}");
                    }
                    JSONObject cfg = null;
                    String cfgRaw = request("GET", "config/v2", null);
                    if (cfgRaw != null && !"null".equals(cfgRaw.trim())) {
                        cfg = new JSONObject(cfgRaw);
                        if (cfg.optBoolean("mantenimientoActivo", false)) {
                            String m = cfg.optString("mensajeMantenimiento", "El sistema esta en mantenimiento.");
                            cb.onResult(false, m, 0);
                            return;
                        }
                        app.getSharedPreferences("chams", 0).edit()
                                .putInt("sesionVersion", cfg.optInt("sesionVersion", 0)).apply();
                    }
                    cb.onResult(true, "ok", expires);
                } catch (Throwable t) {
                    cb.onResult(false, "Error de conexion", 0);
                }
            }
        }).start();
    }

    public static String fetchJson(String path) {
        return request("GET", path, null);
    }
}
