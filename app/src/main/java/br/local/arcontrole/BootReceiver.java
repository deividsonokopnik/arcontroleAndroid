package br.local.arcontrole;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import br.local.arcontrole.web.WebService;

/** Alarmes do sistema somem ao reiniciar o celular ou mudar o horário: reprograma tudo. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context c = context.getApplicationContext();
        Scheduler.rescheduleAll(c);
        if (Prefs.webEnabled(c)) {
            try {
                WebService.start(c);
            } catch (RuntimeException ignored) {
                // Alguns sistemas não deixam iniciar serviço em certos eventos; abre ao abrir o app.
            }
        }
    }
}
