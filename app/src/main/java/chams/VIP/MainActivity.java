package chams.VIP;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final int REQ_OVERLAY = 0x4d2;
    private static final int REQ_NOTIF = 0x7d1;

    private EditText keyInput;
    private TextView status;
    private Button btnLogin;
    private Button btnBuy;
    private TextView btnWhats;
    private SharedPreferences prefs;
    private boolean pendingStart;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("chams", MODE_PRIVATE);

        keyInput = (EditText) findViewById(R.id.keyInput);
        status = (TextView) findViewById(R.id.status);
        btnLogin = (Button) findViewById(R.id.btnLogin);
        btnBuy = (Button) findViewById(R.id.btnBuy);
        btnWhats = (TextView) findViewById(R.id.btnWhats);

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF);
        }

        String saved = prefs.getString("key", "");
        if (!saved.isEmpty()) {
            keyInput.setText(saved);
            License.check(this, saved, new License.Callback() {
                public void onResult(boolean ok, String message, long expiresAt) {
                    if (ok) {
                        pendingStart = true;
                        runOnUiThread(new Runnable() {
                            public void run() {
                                status.setText("Acceso verificado");
                                goPanel();
                            }
                        });
                    }
                }
            });
        }

        btnLogin.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                doLogin();
            }
        });

        btnBuy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openLink(prefs.getString("linkBuy", "https://wa.me/000000000"));
            }
        });

        btnWhats.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openLink(prefs.getString("linkWhats", "https://wa.me/000000000"));
            }
        });

        loadRemoteConfig();
    }

    private void loadRemoteConfig() {
        new Thread(new Runnable() {
            public void run() {
                String loginRaw = License.fetchJson("config/v2/panel/login");
                String linksRaw = License.fetchJson("config/v2/panel/links");
                final String title = parse(loginRaw, "titulo", null);
                final String vip = parse(loginRaw, "vip", null);
                final String sub = parse(loginRaw, "subtitulo", null);
                final String wa = parse(linksRaw, "whatsapp", null);
                final String buy = parse(linksRaw, "getKey", null);
                if (wa != null && wa.startsWith("http")) prefs.edit().putString("linkWhats", wa).apply();
                if (buy != null && buy.startsWith("http")) prefs.edit().putString("linkBuy", buy).apply();
                if (title != null || sub != null) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            TextView t = (TextView) findViewById(R.id.title);
                            TextView s = (TextView) findViewById(R.id.subtitle);
                            if (title != null) t.setText(title + (vip != null ? " " + vip : ""));
                            if (sub != null) s.setText(sub);
                        }
                    });
                }
            }
        }).start();
    }

    private static String parse(String raw, String key, String def) {
        if (raw == null || "null".equals(raw.trim())) return def;
        try {
            JSONObject o = new JSONObject(raw);
            String v = o.optString(key, "");
            return v.isEmpty() ? def : v;
        } catch (Throwable t) {
            return def;
        }
    }

    private void openLink(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable t) {
            Toast.makeText(this, "No se pudo abrir el enlace", Toast.LENGTH_SHORT).show();
        }
    }

    private void doLogin() {
        String key = keyInput.getText().toString().trim().toUpperCase();
        if (key.isEmpty()) {
            Toast.makeText(this, "Ingresa una Key", Toast.LENGTH_SHORT).show();
            return;
        }
        btnLogin.setEnabled(false);
        status.setText("Verificando acceso...");
        License.check(this, key, new License.Callback() {
            public void onResult(final boolean ok, final String message, final long expiresAt) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        btnLogin.setEnabled(true);
                        if (ok) {
                            prefs.edit().putString("key", key).apply();
                            status.setText("Acceso concedido");
                            goPanel();
                        } else {
                            status.setText(message);
                            Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        });
    }

    private void goPanel() {
        if (Settings.canDrawOverlays(this)) {
            startPanel();
            return;
        }
        pendingStart = true;
        status.setText("Necesitas conceder el permiso de superposicion");
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
            startActivityForResult(i, REQ_OVERLAY);
        } catch (Throwable t) {
            Toast.makeText(this, "No se pudo abrir el permiso de superposicion", Toast.LENGTH_SHORT).show();
        }
    }

    private void startPanel() {
        Intent i = new Intent(this, PanelService.class);
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(i);
        } else {
            startService(i);
        }
        finish();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OVERLAY) {
            if (Settings.canDrawOverlays(this)) {
                startPanel();
            } else {
                Toast.makeText(this, "Necesitas dar el permiso de superposicion", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingStart && Settings.canDrawOverlays(this)) {
            pendingStart = false;
            startPanel();
        }
    }
}
