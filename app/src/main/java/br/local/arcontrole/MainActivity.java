package br.local.arcontrole;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import br.local.arcontrole.ir.AcProtocol;
import br.local.arcontrole.ir.AcState;
import br.local.arcontrole.web.WebService;

public class MainActivity extends Activity {
    private static final int MENU_PROTOCOL = 1;
    private static final int MENU_BATTERY = 2;
    private static final int MENU_WEB = 3;

    private AcState state;
    private AcProtocol protocol;

    private TextView txtStatus, txtTemp, txtWarning, txtNext;
    private Button btnMode, btnFan;
    private Switch swSwing;
    private boolean updatingUi = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        txtStatus = findViewById(R.id.txtStatus);
        txtTemp = findViewById(R.id.txtTemp);
        txtWarning = findViewById(R.id.txtWarning);
        txtNext = findViewById(R.id.txtNext);
        btnMode = findViewById(R.id.btnMode);
        btnFan = findViewById(R.id.btnFan);
        swSwing = findViewById(R.id.swSwing);

        findViewById(R.id.btnOn).setOnClickListener(v -> {
            state.power = true;
            sendCurrent();
        });
        findViewById(R.id.btnOff).setOnClickListener(v -> {
            state.power = false;
            sendCurrent();
        });
        findViewById(R.id.btnTempUp).setOnClickListener(v -> changeTemp(+1));
        findViewById(R.id.btnTempDown).setOnClickListener(v -> changeTemp(-1));
        btnMode.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Modo")
                .setSingleChoiceItems(Labels.modeNames(), Labels.indexOf(state.mode), (d, which) -> {
                    state.mode = Labels.MODES[which];
                    d.dismiss();
                    onSettingChanged();
                })
                .show());
        btnFan.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Ventilador")
                .setSingleChoiceItems(Labels.fanNames(), Labels.indexOf(state.fan), (d, which) -> {
                    state.fan = Labels.FANS[which];
                    d.dismiss();
                    onSettingChanged();
                })
                .show());
        swSwing.setOnCheckedChangeListener((b, checked) -> {
            if (updatingUi) return;
            state.swing = checked;
            onSettingChanged();
        });
        findViewById(R.id.btnSchedules).setOnClickListener(
                v -> startActivity(new Intent(this, SchedulesActivity.class)));
        findViewById(R.id.btnOffTimer).setOnClickListener(v -> showOffTimerDialog());

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        state = Prefs.state(this);
        protocol = Prefs.protocol(this);
        Scheduler.rescheduleAll(this);
        if (Prefs.webEnabled(this) && !WebService.isRunning()) WebService.start(this);
        refreshUi();
        checkWarnings();
        Prefs.register(this, prefsListener);
    }

    @Override
    protected void onPause() {
        super.onPause();
        Prefs.unregister(this, prefsListener);
    }

    /** Atualiza a tela quando um comando chega pela interface web. */
    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener = (sp, key) -> {
        runOnUiThread(() -> {
            state = Prefs.state(this);
            protocol = Prefs.protocol(this);
            refreshUi();
        });
    };

    private void checkWarnings() {
        if (!IrSender.hasEmitter(this)) {
            txtWarning.setText("Este celular não tem emissor infravermelho (ou o sistema não o liberou).");
            txtWarning.setVisibility(View.VISIBLE);
            txtWarning.setOnClickListener(null);
        } else if (!Scheduler.canScheduleExact(this)) {
            txtWarning.setText("Toque aqui para permitir alarmes exatos — sem isso os agendamentos podem atrasar.");
            txtWarning.setVisibility(View.VISIBLE);
            txtWarning.setOnClickListener(v -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + getPackageName())));
                }
            });
        } else {
            txtWarning.setVisibility(View.GONE);
        }
    }

    private void changeTemp(int delta) {
        int t = state.temp + delta;
        t = Math.max(protocol.minTemp, Math.min(protocol.maxTemp, t));
        if (t == state.temp) return;
        state.temp = t;
        onSettingChanged();
    }

    /** Como no controle original: mudar algo com o ar ligado envia na hora. */
    private void onSettingChanged() {
        if (state.power) sendCurrent();
        else {
            Prefs.setState(this, state);
            refreshUi();
        }
    }

    private void sendCurrent() {
        state.temp = Math.max(protocol.minTemp, Math.min(protocol.maxTemp, state.temp));
        String err = IrSender.send(this, protocol, state);
        if (err != null) {
            Toast.makeText(this, err, Toast.LENGTH_LONG).show();
        }
        Prefs.setState(this, state);
        refreshUi();
    }

    private void refreshUi() {
        updatingUi = true;
        txtTemp.setText(state.temp + "°");
        txtStatus.setText((state.power ? "● Ligado" : "○ Desligado") + "  ·  protocolo " + protocol.name());
        btnMode.setText("Modo: " + Labels.mode(state.mode));
        btnFan.setText("Ventilador: " + Labels.fan(state.fan));
        swSwing.setChecked(state.swing);
        swSwing.setEnabled(protocol.supportsSwing);
        txtNext.setText(nextEventText());
        updatingUi = false;
    }

    private String nextEventText() {
        long now = System.currentTimeMillis();
        long best = -1;
        String what = null;
        List<Schedule> list = Prefs.schedules(this);
        for (Schedule s : list) {
            if (!s.enabled) continue;
            long t = s.nextTrigger(now);
            if (t > 0 && (best < 0 || t < best)) {
                best = t;
                what = s.turnOn ? "ligar" : "desligar";
            }
        }
        long off = Prefs.offTimerAt(this);
        if (off > now && (best < 0 || off < best)) {
            best = off;
            what = "desligar (timer)";
        }
        if (best < 0) return "Nenhum agendamento ativo.";
        SimpleDateFormat f = new SimpleDateFormat("EEE HH:mm", new Locale("pt", "BR"));
        return "Próximo: " + what + " em " + f.format(new Date(best));
    }

    private void showOffTimerDialog() {
        final int[] minutes = {15, 30, 45, 60, 90, 120, 180, 240, 300, 360, 480};
        String[] labels = new String[minutes.length];
        for (int i = 0; i < minutes.length; i++) {
            int m = minutes[i];
            labels[i] = m < 60 ? m + " minutos" : (m % 60 == 0 ? (m / 60) + (m == 60 ? " hora" : " horas")
                    : (m / 60) + "h" + (m % 60));
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("Desligar daqui a…")
                .setItems(labels, (d, which) -> {
                    long at = System.currentTimeMillis() + minutes[which] * 60_000L;
                    Scheduler.setOffTimer(this, at);
                    Toast.makeText(this, "O ar será desligado às "
                            + new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(at)),
                            Toast.LENGTH_LONG).show();
                    refreshUi();
                });
        if (Prefs.offTimerAt(this) > System.currentTimeMillis()) {
            b.setNeutralButton("Cancelar timer", (d, w) -> {
                Scheduler.cancelOffTimer(this);
                refreshUi();
            });
        }
        b.show();
    }

    private void showProtocolDialog() {
        final AcProtocol[] all = AcProtocol.values();
        String[] names = new String[all.length];
        int current = 0;
        for (int i = 0; i < all.length; i++) {
            names[i] = all[i].label;
            if (all[i] == protocol) current = i;
        }
        final int[] chosen = {current};
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Protocolo do ar")
                .setSingleChoiceItems(names, current, (d, which) -> chosen[0] = which)
                .setPositiveButton("Usar este", (d, w) -> {
                    protocol = all[chosen[0]];
                    Prefs.setProtocol(this, protocol);
                    refreshUi();
                })
                .setNeutralButton("Testar", null)
                .setNegativeButton("Fechar", null)
                .create();
        dlg.setOnShowListener(d -> dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            AcState test = state.copy();
            test.power = true;
            String err = IrSender.send(this, all[chosen[0]], test);
            Toast.makeText(this, err != null ? err
                    : "Enviado \"ligar\" com " + all[chosen[0]].name() + ". O ar apitou?", Toast.LENGTH_SHORT).show();
        }));
        dlg.show();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, MENU_PROTOCOL, 0, "Protocolo / testar");
        menu.add(0, MENU_WEB, 1, "Acesso remoto (web)");
        menu.add(0, MENU_BATTERY, 2, "Ajustes de bateria do app");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == MENU_PROTOCOL) {
            showProtocolDialog();
            return true;
        } else if (item.getItemId() == MENU_WEB) {
            startActivity(new Intent(this, WebActivity.class));
            return true;
        } else if (item.getItemId() == MENU_BATTERY) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
