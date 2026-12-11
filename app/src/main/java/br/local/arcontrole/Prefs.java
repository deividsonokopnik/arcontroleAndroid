package br.local.arcontrole;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import br.local.arcontrole.ir.AcProtocol;
import br.local.arcontrole.ir.AcState;

/** Guarda protocolo, último estado enviado, agendamentos e timer de desligar. */
public final class Prefs {
    private static final String FILE = "arcontrole";
    private static final String K_PROTOCOL = "protocol";
    private static final String K_STATE = "state";
    private static final String K_SCHEDULES = "schedules";
    private static final String K_NEXT_ID = "next_id";
    private static final String K_OFF_TIMER = "off_timer_at";

    private Prefs() { }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static AcProtocol protocol(Context c) {
        return AcProtocol.fromName(sp(c).getString(K_PROTOCOL, AcProtocol.TCL112.name()));
    }

    public static void setProtocol(Context c, AcProtocol p) {
        sp(c).edit().putString(K_PROTOCOL, p.name()).apply();
    }

    public static AcState state(Context c) {
        String raw = sp(c).getString(K_STATE, null);
        if (raw == null) {
            AcState s = new AcState();
            s.power = false;
            return s;
        }
        try {
            return AcState.fromJson(new JSONObject(raw));
        } catch (JSONException e) {
            return new AcState();
        }
    }

    public static void setState(Context c, AcState s) {
        sp(c).edit().putString(K_STATE, s.toJson().toString()).apply();
    }

    public static synchronized List<Schedule> schedules(Context c) {
        List<Schedule> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString(K_SCHEDULES, "[]"));
            for (int i = 0; i < arr.length(); i++) list.add(Schedule.fromJson(arr.getJSONObject(i)));
        } catch (JSONException ignored) { }
        return list;
    }

    public static synchronized void saveSchedules(Context c, List<Schedule> list) {
        JSONArray arr = new JSONArray();
        for (Schedule s : list) arr.put(s.toJson());
        sp(c).edit().putString(K_SCHEDULES, arr.toString()).commit();
    }

    public static synchronized Schedule find(Context c, int id) {
        for (Schedule s : schedules(c)) if (s.id == id) return s;
        return null;
    }

    public static synchronized void upsert(Context c, Schedule s) {
        List<Schedule> list = schedules(c);
        if (s.id == 0) {
            int next = sp(c).getInt(K_NEXT_ID, 1);
            s.id = next;
            sp(c).edit().putInt(K_NEXT_ID, next + 1).commit();
            list.add(s);
        } else {
            boolean found = false;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).id == s.id) { list.set(i, s); found = true; }
            }
            if (!found) list.add(s);
        }
        saveSchedules(c, list);
    }

    public static synchronized void delete(Context c, int id) {
        List<Schedule> list = schedules(c);
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).id == id) list.remove(i);
        saveSchedules(c, list);
    }

    /** Horário (ms) do timer "desligar em...", ou 0 se não houver. */
    public static long offTimerAt(Context c) {
        return sp(c).getLong(K_OFF_TIMER, 0);
    }

    public static void setOffTimerAt(Context c, long at) {
        sp(c).edit().putLong(K_OFF_TIMER, at).commit();
    }

    // ---- Interface web ----
    private static final String K_WEB_ENABLED = "web_enabled";
    private static final String K_WEB_PORT = "web_port";

    public static boolean webEnabled(Context c) {
        return sp(c).getBoolean(K_WEB_ENABLED, false);
    }

    public static void setWebEnabled(Context c, boolean on) {
        sp(c).edit().putBoolean(K_WEB_ENABLED, on).commit();
    }

    public static int webPort(Context c) {
        return sp(c).getInt(K_WEB_PORT, 8080);
    }

    public static void setWebPort(Context c, int port) {
        sp(c).edit().putInt(K_WEB_PORT, port).commit();
    }

    /** Avisa quando algo muda (ex.: comando vindo da interface web) para a tela se atualizar. */
    public static void register(Context c, SharedPreferences.OnSharedPreferenceChangeListener l) {
        sp(c).registerOnSharedPreferenceChangeListener(l);
    }

    public static void unregister(Context c, SharedPreferences.OnSharedPreferenceChangeListener l) {
        sp(c).unregisterOnSharedPreferenceChangeListener(l);
    }
}
