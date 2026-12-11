package br.local.arcontrole.web;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.local.arcontrole.IrSender;
import br.local.arcontrole.Labels;
import br.local.arcontrole.Prefs;
import br.local.arcontrole.Schedule;
import br.local.arcontrole.Scheduler;
import br.local.arcontrole.ir.AcProtocol;
import br.local.arcontrole.ir.AcState;

/**
 * Rotas da interface web:
 *   GET    /                      página de controle
 *   GET    /manifest.webmanifest, /sw.js, /*.png   arquivos do app instalável (PWA)
 *   GET    /api/status            estado, protocolo, timer, agendamentos
 *   POST   /api/state             {power, mode, temp, fan, swing} (campos opcionais) → envia ao ar
 *   POST   /api/offtimer          {minutes}  (0 = cancelar)
 *   POST   /api/schedules         agendamento (id 0 = novo)
 *   DELETE /api/schedules/{id}
 */
public final class ApiHandler implements WebServer.Handler {
    /** Arquivos estáticos permitidos (caminho → tipo). Só o que está aqui é lido dos assets. */
    private static final Map<String, String> STATIC = new HashMap<>();
    static {
        STATIC.put("/manifest.webmanifest", "application/manifest+json; charset=utf-8");
        STATIC.put("/sw.js", "application/javascript; charset=utf-8");
        STATIC.put("/icon-192.png", "image/png");
        STATIC.put("/icon-512.png", "image/png");
        STATIC.put("/icon-maskable-512.png", "image/png");
        STATIC.put("/apple-touch-icon.png", "image/png");
        STATIC.put("/favicon.png", "image/png");
    }

    private final Context ctx;
    private final String page;

    public ApiHandler(Context ctx, String page) {
        this.ctx = ctx.getApplicationContext();
        this.page = page;
    }

    @Override
    public WebServer.Response handle(WebServer.Request r) throws Exception {
        String p = r.path;
        if (p.equals("/") || p.equals("/index.html")) {
            return r.method.equals("GET") ? WebServer.Response.html(page) : notAllowed();
        }
        String type = STATIC.get(p);
        if (type != null) {
            if (!r.method.equals("GET")) return notAllowed();
            byte[] data = readAsset(p.substring(1));
            return data == null ? error(404, "não encontrado") : new WebServer.Response(200, type, data);
        }
        if (p.equals("/api/status")) {
            return r.method.equals("GET") ? WebServer.Response.json(200, status().toString()) : notAllowed();
        }
        if (p.equals("/api/state")) {
            return r.method.equals("POST") ? setState(new JSONObject(body(r))) : notAllowed();
        }
        if (p.equals("/api/offtimer")) {
            if (!r.method.equals("POST")) return notAllowed();
            int minutes = new JSONObject(body(r)).optInt("minutes", 0);
            if (minutes <= 0) Scheduler.cancelOffTimer(ctx);
            else Scheduler.setOffTimer(ctx, System.currentTimeMillis() + Math.min(minutes, 24 * 60) * 60_000L);
            return WebServer.Response.json(200, status().toString());
        }
        if (p.equals("/api/schedules")) {
            return r.method.equals("POST") ? saveSchedule(new JSONObject(body(r))) : notAllowed();
        }
        if (p.startsWith("/api/schedules/")) {
            if (!r.method.equals("DELETE")) return notAllowed();
            int id;
            try { id = Integer.parseInt(p.substring("/api/schedules/".length())); }
            catch (NumberFormatException e) { return error(400, "id inválido"); }
            Scheduler.cancelSchedule(ctx, id);
            Prefs.delete(ctx, id);
            Scheduler.rescheduleAll(ctx);
            return WebServer.Response.json(200, status().toString());
        }
        return error(404, "não encontrado");
    }

    private byte[] readAsset(String name) {
        try (InputStream in = ctx.getAssets().open(name)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) buf.write(b, 0, n);
            return buf.toByteArray();
        } catch (java.io.IOException e) {
            return null;
        }
    }

    private static String body(WebServer.Request r) {
        return r.body == null || r.body.isEmpty() ? "{}" : r.body;
    }

    private WebServer.Response setState(JSONObject in) throws Exception {
        AcProtocol protocol = Prefs.protocol(ctx);
        AcState s = Prefs.state(ctx);
        if (in.has("power")) s.power = in.optBoolean("power", s.power);
        if (in.has("mode")) {
            try { s.mode = AcState.Mode.valueOf(in.optString("mode", "")); }
            catch (IllegalArgumentException e) { return error(400, "modo inválido"); }
        }
        if (in.has("fan")) {
            try { s.fan = AcState.Fan.valueOf(in.optString("fan", "")); }
            catch (IllegalArgumentException e) { return error(400, "ventilador inválido"); }
        }
        if (in.has("temp")) s.temp = in.optInt("temp", s.temp);
        if (in.has("swing")) s.swing = in.optBoolean("swing", s.swing);
        s.temp = Math.max(protocol.minTemp, Math.min(protocol.maxTemp, s.temp));

        // Igual ao controle: com o ar desligado, mudar ajustes só guarda (não liga o ar).
        boolean send = s.power || in.has("power");
        if (send) {
            String err = IrSender.send(ctx, protocol, s);
            if (err != null) return error(502, err);
        }
        Prefs.setState(ctx, s);
        return WebServer.Response.json(200, status().toString());
    }

    private WebServer.Response saveSchedule(JSONObject in) throws Exception {
        Schedule s = new Schedule();
        s.id = in.optInt("id", 0);
        s.enabled = in.optBoolean("enabled", true);
        s.hour = in.optInt("hour", -1);
        s.minute = in.optInt("minute", -1);
        if (s.hour < 0 || s.hour > 23 || s.minute < 0 || s.minute > 59) return error(400, "horário inválido");
        s.days = in.optInt("days", 0) & 0x7F;
        s.turnOn = in.optBoolean("turnOn", true);
        JSONObject st = in.optJSONObject("state");
        s.state = AcState.fromJson(st);
        s.state.power = true;
        AcProtocol protocol = Prefs.protocol(ctx);
        s.state.temp = Math.max(protocol.minTemp, Math.min(protocol.maxTemp, s.state.temp));
        if (s.id != 0 && Prefs.find(ctx, s.id) == null) s.id = 0;
        Prefs.upsert(ctx, s);
        Scheduler.rescheduleAll(ctx);
        return WebServer.Response.json(200, status().toString());
    }

    private JSONObject status() throws Exception {
        AcProtocol protocol = Prefs.protocol(ctx);
        long now = System.currentTimeMillis();
        JSONObject o = new JSONObject();
        o.put("state", Prefs.state(ctx).toJson());
        JSONObject pr = new JSONObject();
        pr.put("name", protocol.name());
        pr.put("label", protocol.label);
        pr.put("minTemp", protocol.minTemp);
        pr.put("maxTemp", protocol.maxTemp);
        pr.put("supportsSwing", protocol.supportsSwing);
        o.put("protocol", pr);
        o.put("now", now);
        long off = Prefs.offTimerAt(ctx);
        o.put("offTimerAt", off > now ? off : 0);
        o.put("irOk", IrSender.hasEmitter(ctx));

        JSONArray arr = new JSONArray();
        List<Schedule> list = Prefs.schedules(ctx);
        long best = -1;
        String what = null;
        for (Schedule s : list) {
            JSONObject j = s.toJson();
            long next = s.enabled ? s.nextTrigger(now) : -1;
            j.put("next", next);
            j.put("summary", s.actionText());
            j.put("daysText", s.daysText());
            arr.put(j);
            if (next > 0 && (best < 0 || next < best)) {
                best = next;
                what = s.turnOn ? "ligar" : "desligar";
            }
        }
        if (off > now && (best < 0 || off < best)) {
            best = off;
            what = "desligar (timer)";
        }
        o.put("schedules", arr);
        JSONObject nx = new JSONObject();
        nx.put("at", best);
        nx.put("what", what == null ? "" : what);
        o.put("next", nx);
        JSONArray modes = new JSONArray();
        for (AcState.Mode m : Labels.MODES) modes.put(new JSONObject().put("id", m.name()).put("label", Labels.mode(m)));
        o.put("modes", modes);
        JSONArray fans = new JSONArray();
        for (AcState.Fan f : Labels.FANS) fans.put(new JSONObject().put("id", f.name()).put("label", Labels.fan(f)));
        o.put("fans", fans);
        return o;
    }

    private static WebServer.Response notAllowed() {
        return error(405, "método não permitido");
    }

    private static WebServer.Response error(int code, String msg) {
        JSONObject o = new JSONObject();
        try { o.put("erro", msg); } catch (Exception ignored) { }
        return WebServer.Response.json(code, o.toString());
    }
}
