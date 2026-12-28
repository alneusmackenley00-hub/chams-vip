package chams.VIP;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import rikka.shizuku.Shizuku;

public class PanelService extends Service {
    private static final String FF = "/storage/emulated/0/Android/data/com.dts.freefireth/files/contentcache/Optional/android";
    private static final String BUNDLES = FF + "/gameassetbundles";
    private static final String SKING_DIR = FF + "/optionalavatarres/gameassetbundles";
    private static final String ORIG_SHADER = "shaders.aAAwqINVg4UjewnSTrS0QWMxEE8~3D";
    private static final String MOD_SHADER = "shaders.Dylan~OFCC~3D";
    private static final String LEGACY_WEAPON = "shaders_solo_arma_8SK_ANTENA ARM.Dylan~OFCC~3D";
    private static final String AVATAR = "optionalab_avatar_66.~2FgZGUNE8yrNe5kuEQXPUJLuAIXs~3D";
    private static final String CHANNEL = "chams_panel";

    private static final int C_BG_TOP = 0xFF14070B;
    private static final int C_BG_BOTTOM = 0xFF070508;
    private static final int C_CARD_TOP = 0xFF1C1116;
    private static final int C_CARD_BOTTOM = 0xFF110B0E;
    private static final int C_STROKE = 0xFF4A1821;
    private static final int C_ACCENT = 0xFFFF3444;
    private static final int C_ACCENT_DARK = 0xFF9B0E1A;
    private static final int C_TEXT = 0xFFF4F1F3;
    private static final int C_MUTED = 0xFF9A8C92;
    private static final int C_DIM = 0xFF6E6068;
    private static final int C_GREEN = 0xFF35D07F;

    private static final int[] FOV_COLORS = {
            0xFFFF3444, 0xFFB44CFF, 0xFF35D07F, 0xFF2AD8FF, 0xFFFFD23F, 0xFFFFFFFF
    };

    private WindowManager wm;
    private View root;
    private View orb;
    private WindowManager.LayoutParams lp;
    private WindowManager.LayoutParams orbLp;
    private boolean minimized;

    private LinearLayout pageVisual;
    private LinearLayout pageAim;
    private LinearLayout pageInfo;
    private TextView tabVisual;
    private TextView tabAim;
    private TextView tabInfo;
    private TextView statusLine;
    private TextView[] infoValues;
    private TextView fovValue;
    private final Map<String, Switch> switches = new HashMap<String, Switch>();
    private final Map<Integer, View> colorDots = new HashMap<Integer, View>();
    private View fovView;
    private WindowManager.LayoutParams fovLp;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private boolean suppress;
    private MediaPlayer music;
    private boolean musicOn;
    private boolean permRequested;
    private boolean polling;
    private int pollCount;
    private int page;

    private static final String[] INJECT_KEYS = {"antena_rojo", "antena_morada", "sking_alok"};

    private final Runnable rgbTick = new Runnable() {
        public void run() {
            if (fovView == null || fovView.getParent() == null) return;
            if (!prefs.getBoolean("fov_rgb", false)) return;
            fovView.invalidate();
            ui.postDelayed(this, 40);
        }
    };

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
                        revertPending();
                        refreshStatus();
                    }
                });
            }
        }
    };

    private final Shizuku.OnBinderReceivedListener binderListener = new Shizuku.OnBinderReceivedListener() {
        public void onBinderReceived() {
            ui.post(new Runnable() {
                public void run() {
                    if (permRequested && !ShizukuHelper.granted() && !ShizukuHelper.rootOk()) {
                        ShizukuHelper.request();
                    }
                    refreshStatus();
                }
            });
        }
    };

    private final Shizuku.OnBinderDeadListener binderDeadListener = new Shizuku.OnBinderDeadListener() {
        public void onBinderDead() {
            ui.post(new Runnable() {
                public void run() {
                    refreshStatus();
                }
            });
        }
    };

    private final Runnable binderPoll = new Runnable() {
        public void run() {
            if (!permRequested) {
                polling = false;
                return;
            }
            if (ShizukuHelper.ping()) {
                polling = false;
                if (ShizukuHelper.granted()) {
                    permRequested = false;
                    retryPending();
                } else {
                    ShizukuHelper.request();
                }
                refreshStatus();
                return;
            }
            pollCount++;
            if (pollCount > 30) {
                polling = false;
                permRequested = false;
                refreshStatus();
                return;
            }
            ui.postDelayed(this, 700);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("chams", MODE_PRIVATE);
        try {
            Shizuku.addRequestPermissionResultListener(permListener);
            Shizuku.addBinderReceivedListenerSticky(binderListener);
            Shizuku.addBinderDeadListener(binderDeadListener);
        } catch (Throwable ignored) {
        }
        startForeground(1, buildNotification());
        showPanel();
        startMusic();
        updateFov();
        refreshStatus();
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
            } else if (music.isPlaying()) {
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
        refreshStatus();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private GradientDrawable grad(int top, int bottom, int radius, int strokeColor) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        g.setCornerRadius(dp(radius));
        if (strokeColor != 0) {
            g.setStroke(dp(1), strokeColor);
        }
        return g;
    }

    private GradientDrawable circle(int inner, int outer, int strokeColor) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{inner, outer});
        g.setShape(GradientDrawable.OVAL);
        g.setStroke(dp(1), strokeColor);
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

    private TextView chipButton(String glyph, int size) {
        TextView t = label(glyph, size, C_TEXT);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(null, Typeface.BOLD);
        t.setBackground(grad(0xFF2A1419, 0xFF160C10, 10, C_STROKE));
        return t;
    }

    private void showPanel() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(grad(C_BG_TOP, C_BG_BOTTOM, 22, 0xFFB31826));
        box.setPadding(dp(12), dp(10), dp(12), dp(11));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        logoLp.rightMargin = dp(8);
        header.addView(logo, logoLp);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = label("CHAMS VIP", 14, C_TEXT);
        title.setTypeface(null, Typeface.BOLD);
        title.setLetterSpacing(0.08f);
        title.setShadowLayer(dp(8), 0, 0, 0xCCFF1F35);
        titles.addView(title);
        TextView sub = label("PREMIUM PANEL", 7, C_ACCENT);
        sub.setTypeface(null, Typeface.BOLD);
        sub.setLetterSpacing(0.22f);
        titles.addView(sub);
        header.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView note = chipButton("♪", 13);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(27), dp(27));
        blp.leftMargin = dp(4);
        header.addView(note, blp);
        note.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                toggleMusic();
            }
        });

        TextView min = chipButton("—", 14);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(dp(27), dp(27));
        mlp.leftMargin = dp(4);
        header.addView(min, mlp);
        min.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                minimize();
            }
        });

        TextView close = chipButton("✕", 12);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(27), dp(27));
        clp.leftMargin = dp(4);
        header.addView(close, clp);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                stopSelf();
            }
        });

        box.addView(header);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tabsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(32));
        tabsLp.topMargin = dp(9);
        tabs.setLayoutParams(tabsLp);

        tabVisual = makeTab("VISUAL");
        LinearLayout.LayoutParams t0 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        t0.rightMargin = dp(3);
        tabs.addView(tabVisual, t0);
        tabAim = makeTab("AIM");
        LinearLayout.LayoutParams t1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        t1.leftMargin = dp(3);
        t1.rightMargin = dp(3);
        tabs.addView(tabAim, t1);
        tabInfo = makeTab("INFO");
        LinearLayout.LayoutParams t2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        t2.leftMargin = dp(3);
        tabs.addView(tabInfo, t2);
        tabVisual.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showPage(0);
            }
        });
        tabAim.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showPage(1);
            }
        });
        tabInfo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showPage(2);
            }
        });
        box.addView(tabs);

        // VISUAL table
        pageVisual = new LinearLayout(this);
        pageVisual.setOrientation(LinearLayout.VERTICAL);
        pageVisual.addView(toggleRow("ANTENA ROJO", "Hologram rojo", "antena_rojo"));
        pageVisual.addView(toggleRow("ANTENA MORADA", "Hologram morada", "antena_morada"));
        pageVisual.addView(toggleRow("SKING ALOK", "Skin Alok", "sking_alok"));

        // AIM table
        pageAim = new LinearLayout(this);
        pageAim.setOrientation(LinearLayout.VERTICAL);
        pageAim.addView(toggleRow("AIM LEGIT", "Aim legit", "aim"));
        pageAim.addView(toggleRow("FOV", "Circulo FOV real", "fov"));
        pageAim.addView(fovSizeRow());
        pageAim.addView(fovColorRow());
        pageAim.addView(toggleRow("FOV AUTO RGB", "Color RGB animado", "fov_rgb"));
        pageAim.addView(toggleRow("ANTI RECORD", "Anti record", "anti_record"));

        // INFO table
        pageInfo = new LinearLayout(this);
        pageInfo.setOrientation(LinearLayout.VERTICAL);
        pageInfo.setBackground(grad(C_CARD_TOP, C_CARD_BOTTOM, 14, C_STROKE));
        pageInfo.setPadding(dp(10), dp(4), dp(10), dp(8));
        LinearLayout.LayoutParams pilp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pilp.topMargin = dp(9);
        pageInfo.setLayoutParams(pilp);

        String[] keys = {"KEY", "SELLER", "EXPIRA", "DEVICE", "SHIZUKU", "ROOT"};
        infoValues = new TextView[keys.length];
        for (int i = 0; i < keys.length; i++) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, dp(7), 0, dp(7));
            TextView k = label(keys[i], 9, C_DIM);
            k.setTypeface(null, Typeface.BOLD);
            k.setLetterSpacing(0.08f);
            r.addView(k, new LinearLayout.LayoutParams(dp(66), ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView v = label("--", 10, C_TEXT);
            v.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            v.setSingleLine(true);
            r.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            infoValues[i] = v;
            pageInfo.addView(r);
            if (i < keys.length - 1) {
                View line = new View(this);
                line.setBackgroundColor(0xFF2A1218);
                pageInfo.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
            }
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36));
        alp.topMargin = dp(10);
        actions.setLayoutParams(alp);

        TextView auth = label("AUTORIZAR SHIZUKU", 9, C_TEXT);
        auth.setGravity(Gravity.CENTER);
        auth.setTypeface(null, Typeface.BOLD);
        auth.setLetterSpacing(0.06f);
        auth.setBackground(grad(0xFFE5202F, 0xFF8E0D17, 12, 0xFFFF4D5A));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.3f);
        al.rightMargin = dp(4);
        actions.addView(auth, al);
        auth.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                requestAccess();
            }
        });

        TextView restore = label("RESTAURAR", 9, C_TEXT);
        restore.setGravity(Gravity.CENTER);
        restore.setTypeface(null, Typeface.BOLD);
        restore.setLetterSpacing(0.06f);
        restore.setBackground(grad(0xFF1E1115, 0xFF120B0E, 12, 0xFF7A1622));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        rl.leftMargin = dp(4);
        actions.addView(restore, rl);
        restore.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                restoreAll();
            }
        });
        pageInfo.addView(actions);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(pageVisual);
        content.addView(pageAim);
        content.addView(pageInfo);
        box.addView(content);

        statusLine = label("", 9, C_MUTED);
        statusLine.setGravity(Gravity.CENTER);
        statusLine.setBackground(grad(0xFF1A0F13, 0xFF120B0E, 10, 0xFF3A141B));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(26));
        slp.topMargin = dp(9);
        statusLine.setLayoutParams(slp);
        box.addView(statusLine);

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

        root = box;
        lp = new WindowManager.LayoutParams(
                dp(300),
                ViewGroup.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(12);
        lp.y = dp(56);
        wm.addView(root, lp);
        showPage(0);
    }

    private TextView makeTab(String text) {
        TextView t = label(text, 10, C_MUTED);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(null, Typeface.BOLD);
        t.setLetterSpacing(0.12f);
        return t;
    }

    private LinearLayout rowBase(String name, String sub) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(grad(C_CARD_TOP, C_CARD_BOTTOM, 13, C_STROKE));
        r.setPadding(dp(10), dp(4), dp(8), dp(4));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        rlp.topMargin = dp(6);
        r.setLayoutParams(rlp);

        View bar = new View(this);
        bar.setBackground(grad(C_ACCENT, C_ACCENT_DARK, 2, 0));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(3), dp(22));
        blp.rightMargin = dp(9);
        r.addView(bar, blp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = label(name, 10, C_TEXT);
        t.setTypeface(null, Typeface.BOLD);
        t.setLetterSpacing(0.05f);
        texts.addView(t);
        TextView s = label(sub, 8, C_MUTED);
        texts.addView(s);
        r.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    private Switch makeSwitch(final String key) {
        final Switch sw = new Switch(this);
        sw.setChecked(prefs.getBoolean(key, false));
        try {
            sw.setThumbTintList(ColorStateList.valueOf(0xFFFF3B4A));
            sw.setTrackTintList(new ColorStateList(
                    new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                    new int[]{0xFF8F0D18, 0xFF2A171C}));
        } catch (Throwable ignored) {
        }
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                if (suppress) return;
                prefs.edit().putBoolean(key, checked).apply();
                if ("antena_rojo".equals(key) || "antena_morada".equals(key)) {
                    if (checked) {
                        String other = "antena_rojo".equals(key) ? "antena_morada" : "antena_rojo";
                        if (prefs.getBoolean(other, false)) {
                            prefs.edit().putBoolean(other, false).apply();
                            setSwitch(other, false);
                        }
                        if (!ShizukuHelper.ready()) {
                            requestAccess();
                            toast("Autoriza Shizuku: se inyectara " + key.toUpperCase().replace("_", " ") + " al conceder");
                            refreshStatus();
                            return;
                        }
                        inject(key, true);
                    } else {
                        inject(key, false);
                    }
                } else if ("sking_alok".equals(key)) {
                    if (checked && !ShizukuHelper.ready()) {
                        requestAccess();
                        toast("Autoriza Shizuku: se inyectara SKING ALOK al conceder");
                        refreshStatus();
                        return;
                    }
                    inject(key, checked);
                } else if ("fov".equals(key)) {
                    updateFov();
                    toast(checked ? "FOV activado" : "FOV desactivado");
                } else if ("fov_rgb".equals(key)) {
                    updateFov();
                    toast(checked ? "FOV AUTO RGB activado" : "FOV AUTO RGB desactivado");
                } else if ("aim".equals(key)) {
                    toast(checked ? "AIM LEGIT activado" : "AIM LEGIT desactivado");
                } else if ("anti_record".equals(key)) {
                    toast(checked ? "ANTI RECORD activado" : "ANTI RECORD desactivado");
                }
                refreshStatus();
            }
        });
        switches.put(key, sw);
        return sw;
    }

    private LinearLayout toggleRow(String name, String sub, final String key) {
        LinearLayout r = rowBase(name, sub);
        r.addView(makeSwitch(key));
        return r;
    }

    private LinearLayout fovSizeRow() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(grad(0xFF170E12, 0xFF0F0A0D, 12, 0xFF33141B));
        r.setPadding(dp(10), 0, dp(10), 0);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34));
        rlp.topMargin = dp(5);
        r.setLayoutParams(rlp);

        TextView k = label("FOV SIZE", 8, C_MUTED);
        k.setTypeface(null, Typeface.BOLD);
        k.setLetterSpacing(0.1f);
        r.addView(k, new LinearLayout.LayoutParams(dp(62), ViewGroup.LayoutParams.WRAP_CONTENT));

        SeekBar sb = new SeekBar(this);
        sb.setMax(230);
        int size = prefs.getInt("fov_size", 90);
        if (size < 30) size = 30;
        if (size > 260) size = 260;
        sb.setProgress(size - 30);
        try {
            sb.setProgressTintList(ColorStateList.valueOf(C_ACCENT));
            sb.setThumbTintList(ColorStateList.valueOf(0xFFFF5C6A));
        } catch (Throwable ignored) {
        }
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        r.addView(sb, sblp);

        fovValue = label(String.valueOf(size), 10, C_TEXT);
        fovValue.setTypeface(null, Typeface.BOLD);
        fovValue.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        fovValue.setSingleLine(true);
        r.addView(fovValue, new LinearLayout.LayoutParams(dp(34), ViewGroup.LayoutParams.WRAP_CONTENT));

        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = progress + 30;
                prefs.edit().putInt("fov_size", v).apply();
                if (fovValue != null) fovValue.setText(String.valueOf(v));
                if (fovView != null) fovView.invalidate();
            }

            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        return r;
    }

    private LinearLayout fovColorRow() {
        LinearLayout r = rowBase("FOV COLOR", "Color del circulo");
        LinearLayout palette = new LinearLayout(this);
        palette.setOrientation(LinearLayout.HORIZONTAL);
        palette.setGravity(Gravity.CENTER_VERTICAL);
        int current = prefs.getInt("fov_color", FOV_COLORS[0]);
        for (int i = 0; i < FOV_COLORS.length; i++) {
            final int col = FOV_COLORS[i];
            final View dot = new View(this);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(18), dp(18));
            dlp.leftMargin = dp(4);
            dot.setLayoutParams(dlp);
            dot.setBackground(colorDotDrawable(col, col == current));
            dot.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    prefs.edit().putInt("fov_color", col).putBoolean("fov_rgb", false).apply();
                    setSwitch("fov_rgb", false);
                    updateColorDots();
                    updateFov();
                    toast("FOV color cambiado");
                }
            });
            colorDots.put(col, dot);
            palette.addView(dot);
        }
        r.addView(palette);
        return r;
    }

    private GradientDrawable colorDotDrawable(int color, boolean selected) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        g.setStroke(dp(selected ? 2 : 1), selected ? 0xFFFFFFFF : 0xFF4A1821);
        return g;
    }

    private void updateColorDots() {
        int current = prefs.getInt("fov_color", FOV_COLORS[0]);
        for (Map.Entry<Integer, View> e : colorDots.entrySet()) {
            e.getValue().setBackground(colorDotDrawable(e.getKey(), e.getKey() == current));
        }
    }

    private void updateFov() {
        if (wm == null) return;
        boolean show = prefs.getBoolean("fov", false);
        ui.removeCallbacks(rgbTick);
        try {
            if (show) {
                if (fovView == null) {
                    fovView = new FovView();
                }
                if (fovLp == null) {
                    fovLp = new WindowManager.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            overlayType(),
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                            PixelFormat.TRANSLUCENT);
                    fovLp.gravity = Gravity.TOP | Gravity.START;
                }
                if (fovView.getParent() == null) {
                    wm.addView(fovView, fovLp);
                }
                fovView.invalidate();
                if (prefs.getBoolean("fov_rgb", false)) {
                    ui.postDelayed(rgbTick, 40);
                }
            } else if (fovView != null && fovView.getParent() != null) {
                wm.removeView(fovView);
            }
        } catch (Throwable ignored) {
        }
    }

    private class FovView extends View {
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);

        FovView() {
            super(PanelService.this);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override
        protected void onDraw(Canvas c) {
            int cx = getWidth() / 2;
            int cy = getHeight() / 2;
            int r = dp(prefs.getInt("fov_size", 90));
            int col;
            if (prefs.getBoolean("fov_rgb", false)) {
                float hue = (SystemClock.uptimeMillis() / 10f) % 360f;
                col = Color.HSVToColor(new float[]{hue, 0.9f, 1f});
            } else {
                col = prefs.getInt("fov_color", FOV_COLORS[0]);
            }

            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeWidth(dp(9));
            glow.setColor(col);
            glow.setAlpha(60);
            c.drawCircle(cx, cy, r, glow);

            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(dp(2));
            line.setColor(col);
            line.setAlpha(255);
            c.drawCircle(cx, cy, r, line);

            dot.setStyle(Paint.Style.FILL);
            dot.setColor(col);
            dot.setAlpha(230);
            c.drawCircle(cx, cy, dp(3), dot);

            line.setStrokeWidth(dp(1));
            int tick = dp(7);
            c.drawLine(cx - tick, cy, cx + tick, cy, line);
            c.drawLine(cx, cy - tick, cx, cy + tick, line);
        }
    }

    private void setSwitch(String key, boolean checked) {
        Switch sw = switches.get(key);
        if (sw == null) return;
        suppress = true;
        sw.setChecked(checked);
        suppress = false;
    }

    private void showPage(int p) {
        page = p;
        if (pageVisual == null || pageAim == null || pageInfo == null) return;
        pageVisual.setVisibility(p == 0 ? View.VISIBLE : View.GONE);
        pageAim.setVisibility(p == 1 ? View.VISIBLE : View.GONE);
        pageInfo.setVisibility(p == 2 ? View.VISIBLE : View.GONE);
        styleTab(tabVisual, p == 0);
        styleTab(tabAim, p == 1);
        styleTab(tabInfo, p == 2);
        refreshStatus();
    }

    private void styleTab(TextView t, boolean active) {
        if (t == null) return;
        t.setTextColor(active ? C_TEXT : C_MUTED);
        t.setBackground(active
                ? grad(0xFFE5202F, 0xFF8E0D17, 12, 0xFFFF4D5A)
                : grad(0xFF1A1014, 0xFF100A0D, 12, C_STROKE));
    }

    private View buildOrb() {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(circle(0xFF2A0D14, 0xFF0C0709, 0xFFFF3B4A));
        ImageView iv = new ImageView(this);
        iv.setImageResource(R.mipmap.ic_launcher);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int sz = dp(42);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(sz, sz, Gravity.CENTER);
        f.addView(iv, flp);
        return f;
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void minimize() {
        if (root == null || wm == null) return;
        int lastX = lp.x;
        int lastY = lp.y;
        try {
            wm.removeView(root);
        } catch (Throwable ignored) {
        }
        try {
            if (orb == null) orb = buildOrb();
            if (orb.getParent() != null) {
                wm.removeView(orb);
            }
            orbLp = new WindowManager.LayoutParams(
                    dp(58), dp(58),
                    overlayType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            orbLp.gravity = Gravity.TOP | Gravity.START;
            orbLp.x = lastX;
            orbLp.y = lastY;
            orb.setOnTouchListener(new View.OnTouchListener() {
                private float downX;
                private float downY;
                private int startX;
                private int startY;
                private boolean moved;

                public boolean onTouch(View v, MotionEvent e) {
                    switch (e.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            downX = e.getRawX();
                            downY = e.getRawY();
                            startX = orbLp.x;
                            startY = orbLp.y;
                            moved = false;
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            float mx = e.getRawX() - downX;
                            float my = e.getRawY() - downY;
                            if (!moved && (Math.abs(mx) > dp(6) || Math.abs(my) > dp(6))) {
                                moved = true;
                            }
                            if (moved) {
                                orbLp.x = startX + (int) mx;
                                orbLp.y = startY + (int) my;
                                wm.updateViewLayout(orb, orbLp);
                            }
                            return true;
                        case MotionEvent.ACTION_UP:
                            if (!moved) {
                                restoreFromOrb();
                            }
                            return true;
                    }
                    return false;
                }
            });
            wm.addView(orb, orbLp);
            minimized = true;
        } catch (Throwable t) {
            try {
                wm.addView(root, lp);
            } catch (Throwable ignored) {
            }
        }
    }

    private void restoreFromOrb() {
        if (orb == null || wm == null) return;
        int x = orbLp != null ? orbLp.x : lp.x;
        int y = orbLp != null ? orbLp.y : lp.y;
        try {
            wm.removeView(orb);
        } catch (Throwable ignored) {
        }
        lp.x = x;
        lp.y = y;
        try {
            if (root.getParent() == null) wm.addView(root, lp);
        } catch (Throwable ignored) {
        }
        minimized = false;
        refreshStatus();
    }

    private void requestAccess() {
        if (ShizukuHelper.ready()) {
            retryPending();
            refreshStatus();
            return;
        }
        if (ShizukuHelper.ping()) {
            if (!ShizukuHelper.granted()) {
                permRequested = true;
                if (!ShizukuHelper.request()) {
                    toast("No se pudo solicitar Shizuku");
                }
            }
        } else {
            permRequested = true;
            toast(ShizukuHelper.installed(this)
                    ? "Abre Shizuku y pulsa INICIAR; esperando..."
                    : "Instala Shizuku primero");
            if (!polling) {
                polling = true;
                pollCount = 0;
                ui.postDelayed(binderPoll, 300);
            }
        }
        refreshStatus();
    }

    private void retryPending() {
        for (String k : INJECT_KEYS) {
            if (prefs.getBoolean(k, false)) inject(k, true);
        }
    }

    private void revertPending() {
        for (String k : INJECT_KEYS) {
            prefs.edit().putBoolean(k, false).apply();
            setSwitch(k, false);
        }
    }

    private void restoreAll() {
        for (String k : INJECT_KEYS) {
            prefs.edit().putBoolean(k, false).apply();
            setSwitch(k, false);
        }
        inject("antena_rojo", false);
        inject("sking_alok", false);
        refreshStatus();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private void refreshStatus() {
        ui.post(new Runnable() {
            public void run() {
                String sh = ShizukuHelper.statusText(PanelService.this);
                if (statusLine != null) {
                    statusLine.setText(sh + "  ·  " + (musicOn ? "phonk on" : "phonk off"));
                }
                if (infoValues == null) return;
                String key = prefs.getString("key", "");
                String dev = Build.MANUFACTURER + " " + Build.MODEL;
                long exp = prefs.getLong("expires", 0L);
                String expText = exp > 0 ? new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(new Date(exp)) : "--";
                infoValues[0].setText(key.isEmpty() ? "--" : key);
                infoValues[1].setText("CHAMS VIP");
                infoValues[2].setText(expText);
                infoValues[3].setText(dev);
                infoValues[4].setText(sh);
                infoValues[5].setText(ShizukuHelper.rootOk() ? "SI" : "NO");
                boolean ready = ShizukuHelper.ready();
                infoValues[4].setTextColor(ready ? C_GREEN : (ShizukuHelper.ping() ? C_ACCENT : C_MUTED));
            }
        });
    }

    private void inject(final String mode, final boolean on) {
        refreshStatus();
        new Thread(new Runnable() {
            public void run() {
                final int code = doInject(mode, on);
                ui.post(new Runnable() {
                    public void run() {
                        if (code == 0) {
                            toast(mode.toUpperCase().replace("_", " ") + (on ? " inyectado" : " restaurado"));
                        } else if (code == -2) {
                            toast("Sin acceso: autoriza Shizuku o root");
                            if (on) {
                                prefs.edit().putBoolean(mode, false).apply();
                                setSwitch(mode, false);
                            }
                        } else {
                            toast("Error de inyeccion " + mode.toUpperCase().replace("_", " ") + " (" + code + ")");
                            if (on) {
                                prefs.edit().putBoolean(mode, false).apply();
                                setSwitch(mode, false);
                            }
                        }
                        refreshStatus();
                    }
                });
            }
        }).start();
    }

    private int cleanOldState() {
        int c = ShizukuHelper.runShell("/system/bin/rm -f '" + BUNDLES + "/" + LEGACY_WEAPON + "'");
        if (c != 0) return c;
        c = ShizukuHelper.runShell("/system/bin/rm -f '" + BUNDLES + "/" + MOD_SHADER + "'");
        if (c != 0) return c;
        c = ShizukuHelper.writeAsset(this, "customeffectOri", BUNDLES + "/" + ORIG_SHADER);
        if (c != 0) return c;
        return ShizukuHelper.writeAsset(this, "fileinfo_orig", FF + "/fileinfo");
    }

    private int doInject(String mode, boolean on) {
        try {
            if ("antena_rojo".equals(mode) || "antena_morada".equals(mode)) {
                int c = cleanOldState();
                if (c != 0) return c;
                if (on) {
                    String shader = "antena_rojo".equals(mode) ? "antena_rojo" : "antena_morada";
                    return ShizukuHelper.writeAsset(this, shader, BUNDLES + "/" + MOD_SHADER);
                }
                return 0;
            }
            if ("sking_alok".equals(mode)) {
                String src = on ? "sking_alok" : "sking_orig";
                return ShizukuHelper.writeAsset(this, src, SKING_DIR + "/" + AVATAR);
            }
            return 0;
        } catch (Throwable t) {
            return -1;
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        try {
            Shizuku.removeRequestPermissionResultListener(permListener);
            Shizuku.removeBinderReceivedListener(binderListener);
            Shizuku.removeBinderDeadListener(binderDeadListener);
        } catch (Throwable ignored) {
        }
        ui.removeCallbacks(binderPoll);
        ui.removeCallbacks(rgbTick);
        if (music != null) {
            try {
                music.stop();
                music.release();
            } catch (Throwable ignored) {
            }
            music = null;
        }
        if (wm != null) {
            try {
                if (root != null && root.getParent() != null) wm.removeView(root);
                if (orb != null && orb.getParent() != null) wm.removeView(orb);
                if (fovView != null && fovView.getParent() != null) wm.removeView(fovView);
            } catch (Throwable ignored) {
            }
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
