package br.local.arcontrole;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

import br.local.arcontrole.web.WebService;

/** Ajustes do acesso remoto pela interface web. */
public class WebActivity extends Activity {
    private Switch swWeb;
    private TextView txtStatus, txtAddresses;
    private EditText edPort;
    private Button btnBattery;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean updating = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_web);
        setTitle("Acesso remoto (web)");
        swWeb = findViewById(R.id.swWeb);
        txtStatus = findViewById(R.id.txtWebStatus);
        txtAddresses = findViewById(R.id.txtAddresses);
        edPort = findViewById(R.id.edPort);
        btnBattery = findViewById(R.id.btnBattery);

        edPort.setText(String.valueOf(Prefs.webPort(this)));

        swWeb.setOnCheckedChangeListener((b, on) -> {
            if (updating) return;
            Prefs.setWebEnabled(this, on);
            WebService.sync(this);
            refreshLater();
        });

        findViewById(R.id.btnSaveWeb).setOnClickListener(v -> save());

        btnBattery.setOnClickListener(v -> {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName()));
            try {
                startActivity(i);
            } catch (RuntimeException e) {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void save() {
        int port;
        try {
            port = Integer.parseInt(edPort.getText().toString().trim());
        } catch (NumberFormatException e) {
            port = -1;
        }
        if (port < 1024 || port > 65535) {
            Toast.makeText(this, "Use uma porta entre 1024 e 65535 (ex.: 8080).", Toast.LENGTH_LONG).show();
            return;
        }
        Prefs.setWebPort(this, port);
        if (Prefs.webEnabled(this)) {
            // Reinicia para aplicar a nova porta
            WebService.stop(this);
            handler.postDelayed(() -> WebService.start(this), 600);
        }
        Toast.makeText(this, "Salvo.", Toast.LENGTH_SHORT).show();
        refreshLater();
    }

    private void refreshLater() {
        handler.postDelayed(this::refresh, 1200);
    }

    private void refresh() {
        updating = true;
        swWeb.setChecked(Prefs.webEnabled(this));
        updating = false;

        int port = Prefs.webPort(this);
        String err = WebService.lastError();
        if (!Prefs.webEnabled(this)) {
            txtStatus.setText("Desativada.");
        } else if (WebService.isRunning()) {
            txtStatus.setText("Rodando. Abra um destes endereços no navegador:");
        } else if (err != null) {
            txtStatus.setText("Erro: " + err);
        } else {
            txtStatus.setText("Iniciando…");
        }

        List<String> ips = WebService.localAddresses();
        StringBuilder sb = new StringBuilder();
        for (String ip : ips) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("http://").append(ip).append(':').append(port);
            if (ip.startsWith("100.")) sb.append("  (Tailscale/VPN)");
        }
        txtAddresses.setText(sb.length() > 0 ? sb.toString() : "Sem rede no momento.");

        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean free = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        btnBattery.setEnabled(!free);
        btnBattery.setText(free ? "Bateria: sem restrição ✓" : "Permitir rodar sem restrição de bateria");
    }
}
