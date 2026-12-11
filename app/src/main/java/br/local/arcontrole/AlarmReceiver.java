package br.local.arcontrole;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import br.local.arcontrole.ir.AcProtocol;
import br.local.arcontrole.ir.AcState;

/** Disparado pelo alarme: envia o comando infravermelho e reprograma o próximo. */
public class AlarmReceiver extends BroadcastReceiver {
    private static final String CHANNEL = "agendamentos";
    /** Quantas vezes o comando agendado é enviado (aumenta a chance de o ar receber). */
    private static final int SCHEDULED_REPEATS = 2;

    @Override
    public void onReceive(Context context, Intent intent) {
        final Context c = context.getApplicationContext();
        final String action = intent.getAction();
        final int id = intent.getIntExtra(Scheduler.EXTRA_ID, -1);
        final PendingResult result = goAsync();
        new Thread(() -> {
            try {
                handle(c, action, id);
            } finally {
                result.finish();
            }
        }).start();
    }

    private void handle(Context c, String action, int id) {
        AcProtocol protocol = Prefs.protocol(c);
        AcState state = Prefs.state(c);
        String what;

        if (Scheduler.ACTION_OFF_TIMER.equals(action)) {
            Prefs.setOffTimerAt(c, 0);
            state.power = false;
            what = "Timer: ar desligado";
        } else if (Scheduler.ACTION_SCHEDULE.equals(action)) {
            Schedule s = Prefs.find(c, id);
            if (s == null || !s.enabled) {
                Scheduler.rescheduleAll(c);
                return;
            }
            if (s.turnOn) {
                state = s.state.copy();
                state.power = true;
                what = "Agendamento: ar ligado (" + Labels.mode(state.mode) + ", " + state.temp + "°C)";
            } else {
                state.power = false;
                what = "Agendamento: ar desligado";
            }
            if (s.days == 0) { // agendamento único: desativa depois de disparar
                s.enabled = false;
                Prefs.upsert(c, s);
            }
        } else {
            return;
        }

        String err = IrSender.sendRepeated(c, protocol, state, SCHEDULED_REPEATS);
        if (err == null) Prefs.setState(c, state);
        Scheduler.rescheduleAll(c);

        String hora = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        notify(c, err == null ? what : "Falha no agendamento", (err == null ? "Enviado às " : "") + hora
                + (err == null ? "" : " · " + err));
    }

    private void notify(Context c, String title, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Agendamentos do ar",
                NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_ac)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        try {
            nm.notify(2, n);
        } catch (SecurityException ignored) {
            // Sem permissão de notificação: o comando já foi enviado mesmo assim.
        }
    }
}
