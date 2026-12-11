package br.local.arcontrole.web;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Servidor HTTP mínimo (sem dependências). Senha via HTTP Basic é opcional:
 * com password null/vazio não pede senha (a autenticação fica a cargo de um proxy, ex.: Caddy).
 * Não usa nada do Android, para poder ser testado fora do celular.
 */
public final class WebServer {

    /** Requisição já lida e autenticada. */
    public static final class Request {
        public final String method;
        public final String path;
        public final Map<String, String> headers;
        public final String body;

        Request(String method, String path, Map<String, String> headers, String body) {
            this.method = method;
            this.path = path;
            this.headers = headers;
            this.body = body;
        }
    }

    public static final class Response {
        public final int status;
        public final String contentType;
        public final byte[] body;

        public Response(int status, String contentType, byte[] body) {
            this.status = status;
            this.contentType = contentType;
            this.body = body;
        }

        public static Response json(int status, String json) {
            return new Response(status, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
        }

        public static Response html(String html) {
            return new Response(200, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8));
        }
    }

    public interface Handler {
        Response handle(Request r) throws Exception;
    }

    public interface Logger {
        void log(String msg);
    }

    private static final int MAX_HEADER = 16 * 1024;
    private static final int MAX_BODY = 64 * 1024;
    private static final int MAX_FAILS = 10;
    private static final long LOCK_MS = 5 * 60 * 1000;

    private final int port;
    private final String user;
    private final String password;
    private final Handler handler;
    private final Logger logger;
    private final ExecutorService pool = Executors.newFixedThreadPool(8);
    private volatile ServerSocket server;
    private volatile boolean running;

    // Proteção contra tentativas de senha: bloqueia por 5 min após 10 erros seguidos.
    private int fails = 0;
    private long lockedUntil = 0;

    public WebServer(int port, String user, String password, Handler handler, Logger logger) {
        this.port = port;
        this.user = user;
        this.password = password;
        this.handler = handler;
        this.logger = logger != null ? logger : m -> { };
    }

    public synchronized void start() throws IOException {
        if (running) return;
        ServerSocket s = new ServerSocket();
        s.setReuseAddress(true);
        s.bind(new InetSocketAddress(port));
        server = s;
        running = true;
        Thread t = new Thread(this::acceptLoop, "web-accept");
        t.setDaemon(true);
        t.start();
        logger.log("Servidor web na porta " + port);
    }

    public synchronized void stop() {
        running = false;
        try {
            if (server != null) server.close();
        } catch (IOException ignored) { }
        pool.shutdownNow();
    }

    public boolean isRunning() {
        return running;
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket c = server.accept();
                pool.execute(() -> serve(c));
            } catch (SocketException e) {
                if (!running) return;
            } catch (IOException e) {
                logger.log("accept: " + e);
            } catch (RuntimeException e) {
                logger.log("accept: " + e); // pool encerrado
                return;
            }
        }
    }

    private void serve(Socket c) {
        try (Socket sock = c) {
            sock.setSoTimeout(10000);
            InputStream in = new BufferedInputStream(sock.getInputStream());
            OutputStream out = sock.getOutputStream();

            String head = readHead(in);
            if (head == null) return;
            String[] lines = head.split("\r\n");
            String[] first = lines[0].split(" ");
            if (first.length < 2) { write(out, Response.json(400, "{\"erro\":\"requisição inválida\"}")); return; }
            String method = first[0].toUpperCase(Locale.ROOT);
            String path = first[1];
            int q = path.indexOf('?');
            if (q >= 0) path = path.substring(0, q);

            Map<String, String> headers = new HashMap<>();
            for (int i = 1; i < lines.length; i++) {
                int p = lines[i].indexOf(':');
                if (p > 0) headers.put(lines[i].substring(0, p).trim().toLowerCase(Locale.ROOT), lines[i].substring(p + 1).trim());
            }

            int len = 0;
            try { len = Integer.parseInt(headers.getOrDefault("content-length", "0")); } catch (NumberFormatException ignored) { }
            if (len < 0 || len > MAX_BODY) { write(out, Response.json(413, "{\"erro\":\"corpo grande demais\"}")); return; }
            byte[] body = new byte[len];
            int read = 0;
            while (read < len) {
                int n = in.read(body, read, len - read);
                if (n < 0) break;
                read += n;
            }

            if (!authorized(headers.get("authorization"))) {
                Response r = Response.json(401, "{\"erro\":\"senha necessária\"}");
                write(out, r, "WWW-Authenticate: Basic realm=\"Ar Controle\", charset=\"UTF-8\"\r\n");
                return;
            }

            Request req = new Request(method, path, headers, new String(body, 0, read, StandardCharsets.UTF_8));
            Response resp;
            try {
                resp = handler.handle(req);
            } catch (Exception e) {
                logger.log("erro em " + method + " " + path + ": " + e);
                resp = Response.json(500, "{\"erro\":\"erro interno\"}");
            }
            write(out, resp);
        } catch (IOException ignored) {
            // conexão caiu ou timeout
        }
    }

    private static String readHead(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int state = 0; // conta \r\n\r\n
        while (buf.size() < MAX_HEADER) {
            int b = in.read();
            if (b < 0) return null;
            buf.write(b);
            if ((state == 0 || state == 2) && b == '\r') state++;
            else if ((state == 1 || state == 3) && b == '\n') state++;
            else state = (b == '\r') ? 1 : 0;
            if (state == 4) {
                String s = buf.toString("ISO-8859-1");
                return s.substring(0, s.length() - 4);
            }
        }
        return null;
    }

    private synchronized boolean authorized(String header) {
        if (password == null || password.isEmpty()) return true;
        long now = System.currentTimeMillis();
        if (now < lockedUntil) return false;
        boolean ok = false;
        if (header != null && header.regionMatches(true, 0, "Basic ", 0, 6)) {
            try {
                String dec = new String(Base64.getDecoder().decode(header.substring(6).trim()), StandardCharsets.UTF_8);
                int p = dec.indexOf(':');
                if (p >= 0) {
                    boolean u = MessageDigest.isEqual(dec.substring(0, p).getBytes(StandardCharsets.UTF_8),
                            user.getBytes(StandardCharsets.UTF_8));
                    boolean s = MessageDigest.isEqual(dec.substring(p + 1).getBytes(StandardCharsets.UTF_8),
                            password.getBytes(StandardCharsets.UTF_8));
                    ok = u & s;
                }
            } catch (IllegalArgumentException ignored) { }
        }
        if (ok) {
            fails = 0;
        } else if (header != null) {
            // só conta tentativas que realmente enviaram senha
            fails++;
            if (fails >= MAX_FAILS) {
                lockedUntil = now + LOCK_MS;
                fails = 0;
                logger.log("Muitas senhas erradas: acesso bloqueado por 5 minutos");
            }
        }
        return ok;
    }

    private static void write(OutputStream out, Response r) throws IOException {
        write(out, r, "");
    }

    private static void write(OutputStream out, Response r, String extraHeaders) throws IOException {
        String head = "HTTP/1.1 " + r.status + " " + reason(r.status) + "\r\n"
                + "Content-Type: " + r.contentType + "\r\n"
                + "Content-Length: " + r.body.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "X-Content-Type-Options: nosniff\r\n"
                + "X-Frame-Options: DENY\r\n"
                + "Connection: close\r\n"
                + extraHeaders
                + "\r\n";
        out.write(head.getBytes(StandardCharsets.ISO_8859_1));
        out.write(r.body);
        out.flush();
    }

    private static String reason(int s) {
        switch (s) {
            case 200: return "OK";
            case 400: return "Bad Request";
            case 401: return "Unauthorized";
            case 404: return "Not Found";
            case 405: return "Method Not Allowed";
            case 413: return "Payload Too Large";
            default: return s >= 500 ? "Internal Server Error" : "OK";
        }
    }
}
