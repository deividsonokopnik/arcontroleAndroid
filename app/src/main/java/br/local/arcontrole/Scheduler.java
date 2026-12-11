package br.local.arcontrole;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.List;

/** Programa os alarmes do sistema para cada agendamento e para o timer de desligar. */
public final class Scheduler {
    public static final String ACTION_SCHEDULE = "br.local.arcontrole.SCHEDULE";
    public static final String ACTION_OFF_TIMER = "br.local.arcontrole.OFF_TIMER";
    public static final String EXTRA_ID = "id";
    private static final int OFF_TIMER_REQUEST = 0;

    private Scheduler() { }

    private static PendingIntent schedulePi(Context c, int id) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_SCHEDULE).putExtra(EXTRA_ID, id);
        return PendingIntent.getBroadcast(c, id, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent offTimerPi(Context c) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION_OFF_TIMER);
        return PendingIntent.getBroadcast(c, OFF_TIMER_REQUEST, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent showAppPi(Context c) {
        Intent i = new Intent(c, MainActivity.class);
        return PendingIntent.getActivity(c, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static boolean canScheduleExact(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return am.canScheduleExactAlarms();
        return true;
    }

    private static void setAlarm(Context c, long at, PendingIntent pi) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (canScheduleExact(c)) {
            // setAlarmClock é o tipo mais confiável: o sistema (inclusive o MIUI) não adia.
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, showAppPi(c)), pi);
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    /** Reprograma tudo (chamado ao abrir o app, ao editar, depois de cada disparo e no boot). */
    public static void rescheduleAll(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        long now = System.currentTimeMillis();
        List<Schedule> list = Prefs.schedules(c);
        for (Schedule s : list) {
            PendingIntent pi = schedulePi(c, s.id);
            long next = s.enabled ? s.nextTrigger(now) : -1;
            if (next > 0) setAlarm(c, next, pi); else am.cancel(pi);
        }
        long off = Prefs.offTimerAt(c);
        if (off > now) {
            setAlarm(c, off, offTimerPi(c));
        } else {
            am.cancel(offTimerPi(c));
            if (off != 0) Prefs.setOffTimerAt(c, 0);
        }
    }

    public static void cancelSchedule(Context c, int id) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(schedulePi(c, id));
    }

    public static void setOffTimer(Context c, long at) {
        Prefs.setOffTimerAt(c, at);
        rescheduleAll(c);
    }

    public static void cancelOffTimer(Context c) {
        Prefs.setOffTimerAt(c, 0);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(offTimerPi(c));
    }
}
