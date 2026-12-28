package chams.VIP;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

public class InjectActivity extends Activity {
    private static final int REQ_OVERLAY = 0x4d3;
    private TextView status;
    private TextView shizukuView;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_inject);
        prefs = getSharedPreferences("chams", MODE_PRIVATE);

        TextView keyView = (TextView) findViewById(R.id.injectKey);
        status = (TextView) findViewById(R.id.injectStatus);
        shizukuView = (TextView) findViewById(R.id.injectShizuku);
        Button btn = (Button) findViewById(R.id.btnInject);

        String key = prefs.getString("key", "");
        keyView.setText(key.isEmpty() ? "CHAMS-XXXX-XXXX-XXXX" : key);

        btn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                go();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (shizukuView != null) {
            shizukuView.setText("SHIZUKU: " + ShizukuHelper.statusText(this));
        }
    }

    private void go() {
        if (!Settings.canDrawOverlays(this)) {
            status.setText("Concede el permiso de superposicion...");
            try {
                startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())), REQ_OVERLAY);
            } catch (Throwable t) {
                Toast.makeText(this, "No se pudo abrir el permiso", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        startPanel();
    }

    private void startPanel() {
        status.setText("Inyectando...");
        Intent i = new Intent(this, PanelService.class);
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(i);
        } else {
            startService(i);
        }
        Toast.makeText(this, "CHAMS VIP activo", Toast.LENGTH_SHORT).show();
        finish();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OVERLAY) {
            if (Settings.canDrawOverlays(this)) {
                startPanel();
            } else {
                status.setText("Necesitas dar el permiso de superposicion");
            }
        }
    }
}
