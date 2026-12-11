package br.local.arcontrole;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Alarmes do sistema somem ao reiniciar o celular ou mudar o horário: reprograma tudo. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Scheduler.rescheduleAll(context.getApplicationContext());
    }
}
