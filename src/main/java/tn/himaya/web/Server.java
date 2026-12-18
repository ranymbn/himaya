package tn.himaya.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tn.himaya.model.AppUser;
import tn.himaya.model.Medical;
import tn.himaya.model.Rider;
import tn.himaya.service.FleetService;
import tn.himaya.util.Json;
import tn.himaya.util.Passwords;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Serveur HTTP (JDK uniquement) : routage, sessions, API JSON, fichiers statiques. */
public class Server {
    private record Session(AppUser user, String csrf) {}

    private final FleetService fleet;
    private final int port;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final Map<String, long[]> failures = new ConcurrentHashMap<>(); // ip -> {nombre, jusqu'à}

    public Server(FleetService fleet, int port) {
        this.fleet = fleet;
        this.port = port;
    }

    public void start() throws IOException {
        HttpServer s = HttpServer.create(new InetSocketAddress(port), 0);
        s.createContext("/", ex -> {
            try {
                route(ex);
            } catch (Exception e) {
                e.printStackTrace();
                try {
                    send(ex, 500, "text/plain; charset=utf-8", "Erreur interne".getBytes(StandardCharsets.UTF_8));
                } catch (Exception ignored) {
                    // connexion déjà fermée
                }
            } finally {
                ex.close();
            }
        });
        s.setExecutor(Executors.newFixedThreadPool(16));
        s.start();
        ScheduledExecutorService ses = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "simulation");
            t.setDaemon(true);
            return t;
        });
        ses.scheduleAtFixedRate(() -> {
            try {
                fleet.tick();
            } catch (Throwable t) {
                t.printStackTrace();
            }
        }, 1, 2, TimeUnit.SECONDS);
    }

    // ------------------------------------------------------------------ routage

    private void route(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod();
        String path = ex.getRequestURI().getPath();
        Session ses = session(ex);

        if (path.startsWith("/static/")) { serveStatic(ex, path.substring(8)); return; }
        if (path.equals("/") ) { redirect(ex, ses == null ? "/login" : home(ses.user())); return; }

        if (path.equals("/login")) {
            if (method.equals("GET")) { html(ex, 200, Pages.login(null)); return; }
            if (method.equals("POST")) { doLogin(ex); return; }
        }
        if (path.equals("/logout") && method.equals("POST")) {
            Map<String, String> f = form(ex);
            if (ses != null && Passwords.same(ses.csrf(), f.getOrDefault("csrf", ""))) sessions.remove(cookie(ex, "HSESS"));
            expireCookie(ex);
            redirect(ex, "/login");
            return;
        }

        if (path.startsWith("/emergency/") && method.equals("GET")) {
            Rider r = fleet.findByToken(path.substring("/emergency/".length()), true);
            ex.getResponseHeaders().set("Referrer-Policy", "no-referrer");
            html(ex, r == null ? 404 : 200, Pages.emergency(r));
            return;
        }

        // --- API appareils (ESP32) : authentifiées par clé appareil
        if (path.equals("/api/telemetry") && method.equals("POST")) {
            String err = fleet.applyTelemetry(form(ex));
            json(ex, err == null ? 200 : 400, err == null ? "{\"ok\":true}" : Json.obj().put("error", err).build());
            return;
        }
        if (path.equals("/api/accident") && method.equals("POST")) {
            String err = fleet.deviceAccident(form(ex));
            json(ex, err == null ? 200 : 400, err == null ? "{\"ok\":true}" : Json.obj().put("error", err).build());
            return;
        }

        // --- tout le reste exige une session
        if (ses == null) {
            if (path.startsWith("/api/")) json(ex, 401, "{\"error\":\"non connecté\"}");
            else redirect(ex, "/login");
            return;
        }
        AppUser u = ses.user();
        boolean chef = u.role == AppUser.Role.CHEF;

        if (path.equals("/rider") && method.equals("GET") && !chef) {
            html(ex, 200, Pages.riderPage(u, ses.csrf(), fleet.rider(u.riderId)));
            return;
        }
        if (path.equals("/rider/medical") && !chef) {
            Rider r = fleet.rider(u.riderId);
            if (method.equals("GET")) { html(ex, 200, Pages.medicalForm(u, ses.csrf(), r, null)); return; }
            if (method.equals("POST")) {
                Map<String, String> f = form(ex);
                if (!Passwords.same(ses.csrf(), f.getOrDefault("csrf", ""))) { send(ex, 403, "text/plain; charset=utf-8", "Jeton CSRF invalide".getBytes(StandardCharsets.UTF_8)); return; }
                Medical m = new Medical();
                m.bloodGroup = clean(f.get("bloodGroup"), 10);
                m.allergies = clean(f.get("allergies"), 120);
                m.conditions = clean(f.get("conditions"), 120);
                m.medications = clean(f.get("medications"), 120);
                m.emergencyName = clean(f.get("emergencyName"), 80);
                String phone = clean(f.get("emergencyPhone"), 20);
                m.emergencyPhone = phone.matches("[0-9+ ]{0,20}") ? phone : "";
                fleet.updateMedical(u.riderId, m, "1".equals(f.get("consentQr")), "1".equals(f.get("consentFleet")));
                html(ex, 200, Pages.medicalForm(u, ses.csrf(), fleet.rider(u.riderId), "Fiche enregistrée."));
                return;
            }
        }
        if (path.equals("/chef") && method.equals("GET") && chef) {
            html(ex, 200, Pages.chefPage(u, ses.csrf()));
            return;
        }
        if (path.startsWith("/chef/rider/") && method.equals("GET") && chef) {
            Rider r = fleet.rider(parseId(path.substring("/chef/rider/".length())));
            if (r == null) { html(ex, 404, Pages.notFound()); return; }
            html(ex, 200, Pages.chefRiderPage(u, ses.csrf(), r));
            return;
        }

        // --- API de l'interface (session)
        if (path.startsWith("/api/rider/") && method.equals("GET")) {
            int id = parseId(path.substring("/api/rider/".length()));
            if (!chef && id != u.riderId) { json(ex, 403, "{\"error\":\"interdit\"}"); return; }
            String j = fleet.riderJson(id, chef);
            json(ex, j == null ? 404 : 200, j == null ? "{\"error\":\"introuvable\"}" : j);
            return;
        }
        if (path.equals("/api/fleet") && method.equals("GET") && chef) {
            json(ex, 200, fleet.fleetJson());
            return;
        }
        if (method.equals("POST") && path.startsWith("/api/")) {
            if (!"himaya".equals(ex.getRequestHeaders().getFirst("X-Requested-With"))) {
                json(ex, 403, "{\"error\":\"requête refusée\"}");
                return;
            }
            Map<String, String> f = form(ex);
            if (path.equals("/api/accident/cancel") && !chef) {
                boolean ok = fleet.cancelAccident(parseId(f.getOrDefault("alertId", "")), u.riderId);
                json(ex, 200, Json.obj().put("ok", ok).build());
                return;
            }
            if (path.equals("/api/alert/resolve") && chef) {
                boolean ok = fleet.resolveAlert(parseId(f.getOrDefault("alertId", "")));
                json(ex, 200, Json.obj().put("ok", ok).build());
                return;
            }
            if (path.equals("/api/demo") && chef) {
                fleet.demo(f.getOrDefault("action", ""), parseId(f.getOrDefault("riderId", "")));
                json(ex, 200, "{\"ok\":true}");
                return;
            }
        }
        if (path.startsWith("/api/")) json(ex, 404, "{\"error\":\"introuvable\"}");
        else html(ex, 404, Pages.notFound());
    }

    private String home(AppUser u) {
        return u.role == AppUser.Role.CHEF ? "/chef" : "/rider";
    }

    private void doLogin(HttpExchange ex) throws IOException {
        String ip = ex.getRemoteAddress().getAddress().getHostAddress();
        long[] f = failures.get(ip);
        if (f != null && f[0] >= 5 && System.currentTimeMillis() < f[1]) {
            html(ex, 429, Pages.login("Trop de tentatives. Réessayez dans une minute."));
            return;
        }
        Map<String, String> form = form(ex);
        AppUser u = fleet.authenticate(form.get("username"), form.get("password"));
        if (u == null) {
            long[] n = failures.computeIfAbsent(ip, k -> new long[]{0, 0});
            n[0]++;
            n[1] = System.currentTimeMillis() + 60_000;
            html(ex, 401, Pages.login("Identifiant ou mot de passe incorrect."));
            return;
        }
        failures.remove(ip);
        String token = Passwords.token(24);
        sessions.put(token, new Session(u, Passwords.token(16)));
        ex.getResponseHeaders().add("Set-Cookie", "HSESS=" + token + "; Path=/; HttpOnly; SameSite=Lax");
        redirect(ex, home(u));
    }

    // ------------------------------------------------------------------ utilitaires HTTP

    private Session session(HttpExchange ex) {
        String t = cookie(ex, "HSESS");
        return t == null ? null : sessions.get(t);
    }

    private String cookie(HttpExchange ex, String name) {
        String h = ex.getRequestHeaders().getFirst("Cookie");
        if (h == null) return null;
        for (String part : h.split(";")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length == 2 && kv[0].equals(name)) return kv[1];
        }
        return null;
    }

    private void expireCookie(HttpExchange ex) {
        ex.getResponseHeaders().add("Set-Cookie", "HSESS=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax");
    }

    private Map<String, String> form(HttpExchange ex) throws IOException {
        Map<String, String> m = new HashMap<>();
        try (InputStream in = ex.getRequestBody()) {
            byte[] body = in.readNBytes(65_536);
            String s = new String(body, StandardCharsets.UTF_8);
            if (s.isBlank()) return m;
            for (String pair : s.split("&")) {
                String[] kv = pair.split("=", 2);
                String k = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
                String v = kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "";
                m.put(k, v);
            }
        }
        return m;
    }

    private static String clean(String s, int max) {
        if (s == null) return "";
        s = s.replaceAll("[\\p{Cntrl}]", " ").trim();
        return s.length() > max ? s.substring(0, max) : s;
    }

    private static int parseId(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void html(HttpExchange ex, int code, String body) throws IOException {
        send(ex, code, "text/html; charset=utf-8", body.getBytes(StandardCharsets.UTF_8));
    }

    private void json(HttpExchange ex, int code, String body) throws IOException {
        send(ex, code, "application/json; charset=utf-8", body.getBytes(StandardCharsets.UTF_8));
    }

    private void redirect(HttpExchange ex, String to) throws IOException {
        ex.getResponseHeaders().set("Location", to);
        send(ex, 302, "text/plain; charset=utf-8", new byte[0]);
    }

    private void send(HttpExchange ex, int code, String type, byte[] body) throws IOException {
        var h = ex.getResponseHeaders();
        h.set("Content-Type", type);
        h.set("X-Content-Type-Options", "nosniff");
        h.set("X-Frame-Options", "DENY");
        h.set("Content-Security-Policy", "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; script-src 'self'; frame-ancestors 'none'");
        if (!h.containsKey("Cache-Control")) h.set("Cache-Control", "no-store");
        if (code == 302 || body.length == 0) {
            ex.sendResponseHeaders(code, -1);
        } else {
            ex.sendResponseHeaders(code, body.length);
            ex.getResponseBody().write(body);
        }
    }

    private void serveStatic(HttpExchange ex, String name) throws IOException {
        if (!name.matches("[A-Za-z0-9._-]+")) { html(ex, 404, Pages.notFound()); return; }
        try (InputStream in = Server.class.getResourceAsStream("/static/" + name)) {
            if (in == null) { html(ex, 404, Pages.notFound()); return; }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            in.transferTo(out);
            String type = name.endsWith(".css") ? "text/css; charset=utf-8"
                    : name.endsWith(".js") ? "application/javascript; charset=utf-8" : "text/plain; charset=utf-8";
            ex.getResponseHeaders().set("Cache-Control", "no-cache");
            send(ex, 200, type, out.toByteArray());
        }
    }
}
