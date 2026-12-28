package chams.VIP;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

import rikka.shizuku.Shizuku;

public class PanelService extends Service {
    private static final String FF = "/storage/emulated/0/Android/data/com.dts.freefireth/files/contentcache/Optional/android";
    private static final String BUNDLES = FF + "/gameassetbundles";
    private static final String ORIG_SHADER = "shaders.aAAwqINVg4UjewnSTrS0QWMxEE8~3D";
    private static final String MOD_SHADER = "shaders.Dylan~OFCC~3D";
    private static final String MOD_WEAPON = "shaders_solo_arma_8SK_ANTENA ARM.Dylan~OFCC~3D";
    private static final String CHANNEL = "chams_panel";

    private WindowManager wm;
    private View root;
    private WindowManager.LayoutParams lp;
    private TextView status;
    private TextView infoBox;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private boolean suppress;
    private MediaPlayer music;
    private boolean musicOn;
    private boolean permRequested;

    private final Shizuku.OnRequestPermissionResultListener permListener = new Shizuku.OnRequestPermissionResultListener() {
        public void onRequestPermissionResult(int requestCode, int grantResult) {
            if (requestCode != ShizukuHelper.REQUEST_CODE) return;
            permRequested = false;
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                ui.post(new Runnable() {
                    public void run() {
                        toast("Shizuku autorizado");
                        retryPending();
                        refreshStatus();
                    }
                });
            } else {
                ui.post(new Runnable() {
                    public void run() {
                        toast("Permiso Shizuku denegado");
                        refreshStatus();
                    }
                });
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("chams", MODE_PRIVATE);
        try {
            Shizuku.addRequestPermissionResultListener(permListener);
        } catch (Throwable ignored) {
        }
        startForeground(1, buildNotification());
        showPanel();
        startMusic();
    }

    private Notification buildNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "CHAMS VIP", NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setContentTitle("CHAMS VIP")
                .setContentText("Panel activo")
                .setSmallIcon(android.R.drawable.ic_menu_manage)
                .setOngoing(true);
        return b.build();
    }

    private void startMusic() {
        try {
            if (music == null) {
                music = MediaPlayer.create(this, R.raw.phonk);
                if (music != null) {
                    music.setLooping(true);
                    music.setVolume(0.7f, 0.7f);
                }
            }
            if (music != null && !music.isPlaying()) {
                music.start();
                musicOn = true;
            }
        } catch (Throwable ignored) {
        }
    }

    private void toggleMusic() {
        try {
            if (music == null) {
                startMusic();
                return;
            }
            if (music.isPlaying()) {
                music.pause();
                musicOn = false;
                toast("Musica off");
            } else {
                music.start();
                musicOn = true;
                toast("Phonk on");
            }
        } catch (Throwable ignored) {
        }
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private GradientDrawable bg(int color, int radius, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        if (stroke != 0) {
            g.setStroke(dp(1), stroke);
        }
        return g;
    }

    private TextView label(String text, int size, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    private void showPanel() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (root != null) {
            try {
                wm.removeView(root);
            } catch (Throwable ignored) {
            }
        }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(bg(0xEE0B0B0F, 14, 0xFFE11D2A));
        box.setPadding(dp(10), dp(8), dp(10), dp(10));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        logoLp.rightMargin = dp(6);
        header.addView(logo, logoLp);

        TextView title = label("CHAMS VIP", 13, 0xFFE11D2A);
        title.setTypeface(null, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView note = label("♪", 14, 0xFF9A9AA6);
        note.setPadding(dp(6), 0, dp(6), 0);
        note.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                toggleMusic();
            }
        });
        header.addView(note);

        TextView min = label("—", 16, 0xFF9A9AA6);
        min.setPadding(dp(6), 0, dp(6), 0);
        min.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                toast("Panel minimizado");
            }
        });
        header.addView(min);

        TextView close = label("✕", 14, 0xFF9A9AA6);
        close.setPadding(dp(6), 0, dp(4), 0);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                stopSelf();
            }
        });
        header.addView(close);
        box.addView(header);

        box.addView(row("AIM", "AIM LEGIT", "aim"));
        box.addView(row("HOLO ANTENA", "Visual hologram antenna", "antena"));
        box.addView(row("HOLO ARMAS", "Visual hologram weapons", "armas"));
        box.addView(row("INFO", "KEY / SELLER / DEVICE", "info"));

        infoBox = label("", 10, 0xFF9A9AA6);
        infoBox.setPadding(dp(4), dp(6), dp(4), 0);
        infoBox.setLineSpacing(dp(3), 1f);
        infoBox.setVisibility(prefs.getBoolean("info", false) ? View.VISIBLE : View.GONE);
        box.addView(infoBox);

        status = label("", 9, 0xFF7A7A88);
        status.setPadding(dp(4), dp(4), dp(4), 0);
        box.addView(status);

        root = box;
        lp = new WindowManager.LayoutParams(
                dp(250),
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(12);
        lp.y = dp(140);

        header.setOnTouchListener(new View.OnTouchListener() {
            private float dx;
            private float dy;

            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX() - lp.x;
                        dy = e.getRawY() - lp.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = (int) (e.getRawX() - dx);
                        lp.y = (int) (e.getRawY() - dy);
                        wm.updateViewLayout(root, lp);
                        return true;
                }
                return false;
            }
        });

        wm.addView(root, lp);
        refreshStatus();
    }

    private LinearLayout row(String name, String sub, final String key) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(bg(0xFF14141A, 10, 0xFF23232C));
        r.setPadding(dp(10), dp(4), dp(6), dp(4));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
        rlp.topMargin = dp(6);
        r.setLayoutParams(rlp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = label(name, 11, 0xFFF2F2F5);
        t.setTypeface(null, Typeface.BOLD);
        texts.addView(t);
        TextView s = label(sub, 8, 0xFF7A7A88);
        texts.addView(s);
        r.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(prefs.getBoolean(key, false));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                if (suppress) return;
                prefs.edit().putBoolean(key, checked).apply();
                if ("antena".equals(key) || "armas".equals(key)) {
                    if (checked && !ShizukuHelper.ready()) {
                        if (!permRequested) {
                            permRequested = true;
                            ShizukuHelper.request();
                        }
                        toast("Autorise Shizuku (o root) y se inyectara " + key.toUpperCase());
                        refreshStatus();
                        return;
                    }
                    inject(key, checked);
                } else if ("info".equals(key)) {
                    infoBox.setVisibility(checked ? View.VISIBLE : View.GONE);
                    refreshStatus();
                } else {
                    toast(checked ? "AIM LEGIT activado" : "AIM LEGIT desactivado");
                }
            }
        });
        r.addView(sw);
        return r;
    }

    private void retryPending() {
        if (prefs.getBoolean("antena", false)) inject("antena", true);
        if (prefs.getBoolean("armas", false)) inject("armas", true);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private void refreshStatus() {
        ui.post(new Runnable() {
            public void run() {
                if (infoBox == null || status == null) return;
                String key = prefs.getString("key", "");
                String dev = Build.MANUFACTURER + " " + Build.MODEL;
                infoBox.setText("KEY: " + key
                        + "\nSELLER: CHAMS VIP"
                        + "\nDEVICE: " + dev
                        + "\nANTENA: " + (prefs.getBoolean("antena", false) ? "ON" : "OFF")
                        + "   ARMAS: " + (prefs.getBoolean("armas", false) ? "ON" : "OFF"));
                status.setText(ShizukuHelper.statusText() + "  |  " + (musicOn ? "phonk on" : "phonk off"));
            }
        });
    }

    private File cacheFile(String asset) throws Exception {
        File dir = getExternalCacheDir();
        if (dir == null) dir = getCacheDir();
        File out = new File(dir, asset);
        InputStream in = getAssets().open(asset);
        OutputStream os = new FileOutputStream(out);
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) {
            os.write(buf, 0, n);
        }
        os.close();
        in.close();
        return out;
    }

    private void inject(final String mode, final boolean on) {
        refreshStatus();
        new Thread(new Runnable() {
            public void run() {
                int code;
                try {
                    String cmd;
                    if ("antena".equals(mode)) {
                        if (on) {
                            String fi = cacheFile("fileinfo_mod").getAbsolutePath();
                            String ha = cacheFile("holo_antena").getAbsolutePath();
                            cmd = "mkdir -p '" + BUNDLES + "'"
                                    + " && cp -f '" + fi + "' '" + FF + "/fileinfo'"
                                    + " && cp -f '" + ha + "' '" + BUNDLES + "/" + MOD_SHADER + "'"
                                    + " && chmod 644 '" + FF + "/fileinfo' '" + BUNDLES + "/" + MOD_SHADER + "'";
                        } else {
                            String fi = cacheFile("fileinfo_orig").getAbsolutePath();
                            String or = cacheFile("customeffectOri").getAbsolutePath();
                            cmd = "cp -f '" + fi + "' '" + FF + "/fileinfo'"
                                    + " ; cp -f '" + or + "' '" + BUNDLES + "/" + ORIG_SHADER + "'"
                                    + " ; rm -f '" + BUNDLES + "/" + MOD_SHADER + "'";
                        }
                    } else {
                        if (on) {
                            String hw = cacheFile("holo_armas").getAbsolutePath();
                            cmd = "mkdir -p '" + BUNDLES + "'"
                                    + " && cp -f '" + hw + "' '" + BUNDLES + "/" + MOD_WEAPON + "'"
                                    + " && chmod 644 '" + BUNDLES + "/" + MOD_WEAPON + "'";
                        } else {
                            cmd = "rm -f '" + BUNDLES + "/" + MOD_WEAPON + "'";
                        }
                    }
                    code = ShizukuHelper.runShell(cmd);
                } catch (Throwable t) {
                    code = -1;
                }
                final int c = code;
                ui.post(new Runnable() {
                    public void run() {
                        if (c == 0) {
                            toast(mode.toUpperCase() + (on ? " inyectado" : " restaurado"));
                        } else if (c == -2) {
                            toast("Sin acceso: autoriza Shizuku o root");
                        } else {
                            toast("Error de inyeccion " + mode.toUpperCase() + " (" + c + ")");
                        }
                        refreshStatus();
                    }
                });
            }
        }).start();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        try {
            Shizuku.removeRequestPermissionResultListener(permListener);
        } catch (Throwable ignored) {
        }
        if (music != null) {
            try {
                music.stop();
                music.release();
            } catch (Throwable ignored) {
            }
            music = null;
        }
        if (wm != null && root != null) {
            try {
                wm.removeView(root);
            } catch (Throwable ignored) {
            }
            root = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
