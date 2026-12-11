package br.local.arcontrole.web;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import br.local.arcontrole.Prefs;
import br.local.arcontrole.R;
import br.local.arcontrole.WebActivity;

/** Mantém o servidor web rodando em primeiro plano (com notificação fixa). */
public class WebService extends Service {
    private static final String TAG = "ArControle";
    private static final String CHANNEL = "web";
    private static final int NOTIF_ID = 10;

    private static volatile String lastError = null;
    private static volatile boolean running = false;

    private WebServer server;
    private PowerManager.WakeLock wakeLock;
    private WifiManager.WifiLock wifiLock;

    public static boolean isRunning() {
        return running;
    }

    public static String lastError() {
        return lastError;
    }

    public static void start(Context c) {
        c.startForegroundService(new Intent(c, WebService.class));
    }

    public static void stop(Context c) {
        c.stopService(new Intent(c, WebService.class));
    }

    /** Liga ou desliga o serviço conforme a opção salva. */
    public static void sync(Context c) {
        if (Prefs.webEnabled(c)) start(c); else stop(c);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        int port = Prefs.webPort(this);
        startInForeground("Iniciando na porta " + port + "…");
        if (server == null) {
            try {
                String page = readAsset("index.html");
                server = new WebServer(port, "", null,
                        new ApiHandler(this, page), msg -> Log.i(TAG, msg));
                server.start();
                lastError = null;
                running = true;
                acquireLocks();
            } catch (IOException e) {
                server = null;
                lastError = "Não foi possível abrir a porta " + port + ": " + e.getMessage();
                Log.e(TAG, lastError, e);
                running = false;
                stopSelf();
                return START_NOT_STICKY;
            }
        }
        startInForeground(addressesText(port));
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (server != null) server.stop();
        server = null;
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void acquireLocks() {
        // Mantém CPU e Wi-Fi acordados para o servidor responder com a tela apagada.
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ArControle:web");
        wakeLock.acquire();
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null) {
            int mode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY : WifiManager.WIFI_MODE_FULL_HIGH_PERF;
            wifiLock = wm.createWifiLock(mode, "ArControle:web");
            wifiLock.acquire();
        }
    }

    private void startInForeground(String text) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Interface web",
                NotificationManager.IMPORTANCE_MIN));
        PendingIntent open = PendingIntent.getActivity(this, 3, new Intent(this, WebActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_ac)
                .setContentTitle("Interface web ativa")
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    private String addressesText(int port) {
        List<String> ips = localAddresses();
        if (ips.isEmpty()) return "Porta " + port + " (sem rede no momento)";
        return "http://" + ips.get(0) + ":" + port;
    }

    /** Endereços IPv4 do celular (Wi-Fi, Tailscale/VPN...), exceto loopback. */
    public static List<String> localAddresses() {
        List<String> out = new ArrayList<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) {
                        String ip = a.getHostAddress();
                        String name = ni.getName();
                        // Wi-Fi primeiro
                        if (name.startsWith("wlan")) out.add(0, ip); else out.add(ip);
                    }
                }
            }
        } catch (Exception ignored) { }
        return out;
    }

    private String readAsset(String name) throws IOException {
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) buf.write(b, 0, n);
            return new String(buf.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
