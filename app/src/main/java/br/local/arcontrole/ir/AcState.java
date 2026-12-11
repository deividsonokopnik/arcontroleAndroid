package br.local.arcontrole.ir;

import org.json.JSONException;
import org.json.JSONObject;

/** Estado desejado do ar-condicionado (o que um controle remoto "lembra"). */
public final class AcState {
    public enum Mode { AUTO, COOL, DRY, FAN, HEAT }
    public enum Fan { AUTO, LOW, MED, HIGH }

    public boolean power = true;
    public Mode mode = Mode.COOL;
    public int temp = 23;
    public Fan fan = Fan.AUTO;
    public boolean swing = false;

    public AcState copy() {
        AcState s = new AcState();
        s.power = power; s.mode = mode; s.temp = temp; s.fan = fan; s.swing = swing;
        return s;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("power", power);
            o.put("mode", mode.name());
            o.put("temp", temp);
            o.put("fan", fan.name());
            o.put("swing", swing);
        } catch (JSONException ignored) { }
        return o;
    }

    public static AcState fromJson(JSONObject o) {
        AcState s = new AcState();
        if (o == null) return s;
        s.power = o.optBoolean("power", true);
        try { s.mode = Mode.valueOf(o.optString("mode", "COOL")); } catch (IllegalArgumentException e) { s.mode = Mode.COOL; }
        s.temp = o.optInt("temp", 23);
        try { s.fan = Fan.valueOf(o.optString("fan", "AUTO")); } catch (IllegalArgumentException e) { s.fan = Fan.AUTO; }
        s.swing = o.optBoolean("swing", false);
        return s;
    }
}
