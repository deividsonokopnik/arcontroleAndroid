package br.local.arcontrole;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;

import br.local.arcontrole.ir.AcState;

/** Um agendamento: em tal horário (e dias), liga com tal configuração ou desliga. */
public final class Schedule {
    /** Bits dos dias, na ordem do Calendar: bit 0 = domingo ... bit 6 = sábado. 0 = só uma vez. */
    public int days = 0;
    public int id;
    public boolean enabled = true;
    public int hour = 7;
    public int minute = 0;
    public boolean turnOn = true;
    public AcState state = new AcState();

    private static final String[] DAY_SHORT = {"Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb"};

    public static boolean hasDay(int days, int calendarDay) {
        return (days & (1 << (calendarDay - 1))) != 0;
    }

    /** Próximo disparo depois de "nowMillis", ou -1 se não houver. */
    public long nextTrigger(long nowMillis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(nowMillis);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        for (int i = 0; i < 8; i++) {
            boolean dayOk = days == 0 || hasDay(days, c.get(Calendar.DAY_OF_WEEK));
            if (dayOk && c.getTimeInMillis() > nowMillis) return c.getTimeInMillis();
            c.add(Calendar.DAY_OF_MONTH, 1);
        }
        return -1;
    }

    public String timeText() {
        return String.format(java.util.Locale.ROOT, "%02d:%02d", hour, minute);
    }

    public String daysText() {
        if (days == 0) return "Uma vez";
        if (days == 0x7F) return "Todos os dias";
        if (days == 0x3E) return "Seg a Sex";
        if (days == 0x41) return "Fins de semana";
        StringBuilder sb = new StringBuilder();
        // Mostra começando na segunda-feira
        int[] order = {2, 3, 4, 5, 6, 7, 1};
        for (int d : order) {
            if (hasDay(days, d)) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(DAY_SHORT[d - 1]);
            }
        }
        return sb.toString();
    }

    public String actionText() {
        if (!turnOn) return "Desligar";
        return "Ligar · " + Labels.mode(state.mode) + " · " + state.temp + "°C · vent. " + Labels.fan(state.fan);
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("enabled", enabled);
            o.put("hour", hour);
            o.put("minute", minute);
            o.put("days", days);
            o.put("turnOn", turnOn);
            o.put("state", state.toJson());
        } catch (JSONException ignored) { }
        return o;
    }

    public static Schedule fromJson(JSONObject o) {
        Schedule s = new Schedule();
        s.id = o.optInt("id", 0);
        s.enabled = o.optBoolean("enabled", true);
        s.hour = o.optInt("hour", 7);
        s.minute = o.optInt("minute", 0);
        s.days = o.optInt("days", 0);
        s.turnOn = o.optBoolean("turnOn", true);
        s.state = AcState.fromJson(o.optJSONObject("state"));
        return s;
    }
}
