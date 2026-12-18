package tn.himaya.service;

import tn.himaya.model.*;
import tn.himaya.model.Alert.State;
import tn.himaya.model.Alert.Type;
import tn.himaya.util.Json;
import tn.himaya.util.Passwords;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Coeur métier : livreurs, motos (jumeaux numériques), alertes, simulation de capteurs.
 * Toutes les méthodes publiques sont synchronisées (accès concurrents du serveur HTTP).
 */
public class FleetService {
    public static final long CANCEL_WINDOW_MS = 10_000;
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.of("Africa/Tunis"));

    private final Map<Integer, Rider> riders = new LinkedHashMap<>();
    private final Map<String, AppUser> users = new HashMap<>();
    private final List<Alert> alerts = new ArrayList<>();
    private final Map<Integer, LinkedList<String>> scans = new HashMap<>();
    private final Random rnd = new Random();
    private final String baseUrl;
    private int alertSeq = 1;
    private boolean simulationOn = true;
    private final Properties tokens = new Properties();
    private final Path tokenFile = Path.of("himaya-data", "qr-tokens.properties");

    public FleetService(String baseUrl) {
        this.baseUrl = baseUrl;
        loadTokens();
        seed();
    }

    public String baseUrl() { return baseUrl; }

    // ------------------------------------------------------------------ données de démonstration

    /** Les jetons des QR codes sont conservés dans un fichier pour que les QR imprimés restent valables après un redémarrage. */
    private void loadTokens() {
        try (InputStream in = Files.newInputStream(tokenFile)) {
            tokens.load(in);
        } catch (IOException e) {
            // premier démarrage : le fichier sera créé
        }
    }

    private String qrTokenFor(int id) {
        String key = "rider." + id;
        String t = tokens.getProperty(key);
        if (t == null) {
            t = Passwords.token(9);
            tokens.setProperty(key, t);
            try {
                Files.createDirectories(tokenFile.getParent());
                try (OutputStream out = Files.newOutputStream(tokenFile)) {
                    tokens.store(out, "Jetons des QR codes Himaya : ne pas partager");
                }
            } catch (IOException e) {
                System.err.println("Impossible d'écrire " + tokenFile + " : " + e.getMessage());
            }
        }
        return t;
    }

    private void seed() {
        addUser("chef", "chef123", AppUser.Role.CHEF, 0);
        addRider(1, "ahmed", "Ahmed Ben Salah", "Yamaha NMAX 125", "TUN-1021", 18450, 36.4513, 10.7357,
                "O+", "Pénicilline", "Aucune", "Aucun", "Salma Ben Salah", "+216 00 000 001");
        addRider(2, "youssef", "Youssef Mansour", "Honda PCX 125", "TUN-2044", 32120, 36.4560, 10.7420,
                "A+", "Aucune connue", "Asthme léger", "Ventoline", "Nadia Mansour", "+216 00 000 002");
        addRider(3, "karim", "Karim Trabelsi", "Piaggio Liberty 125", "TUN-3307", 41800, 36.4470, 10.7290,
                "B-", "Arachides", "Aucune", "Aucun", "Hichem Trabelsi", "+216 00 000 003");
        addRider(4, "mehdi", "Mehdi Saidi", "Sym Symphony 125", "TUN-4410", 12900, 36.4590, 10.7330,
                "AB+", "Aucune connue", "Diabète de type 1", "Insuline", "Rim Saidi", "+216 00 000 004");
        addRider(5, "sami", "Sami Rezgui", "Kymco Agility 125", "TUN-5518", 27600, 36.4430, 10.7400,
                "O-", "Latex", "Aucune", "Aucun", "Amine Rezgui", "+216 00 000 005");
        riders.get(2).moto.parts.get("brakeFront").value = 78;
        riders.get(3).moto.parts.get("chain").value = 83;
        riders.get(4).vitals.hoursOnRoad = 8.8;
        riders.get(5).moto.parts.get("tireRear").value = 1.75;
    }

    private void addUser(String username, String password, AppUser.Role role, int riderId) {
        String salt = Passwords.newSalt();
        users.put(username, new AppUser(username, salt, Passwords.hash(salt, password), role, riderId));
    }

    private void addRider(int id, String username, String name, String model, String plate, int km,
                          double lat, double lon, String blood, String allergies, String conditions,
                          String meds, String ecName, String ecPhone) {
        Rider r = new Rider(id, name, System.getProperty("himaya.deviceKeyPrefix", "demo-key-") + id, qrTokenFor(id), new Moto(model, plate, km), lat, lon);
        r.medical.bloodGroup = blood;
        r.medical.allergies = allergies;
        r.medical.conditions = conditions;
        r.medical.medications = meds;
        r.medical.emergencyName = ecName;
        r.medical.emergencyPhone = ecPhone;
        riders.put(id, r);
        addUser(username, "liv123", AppUser.Role.LIVREUR, id);
    }

    // ------------------------------------------------------------------ comptes

    public synchronized AppUser authenticate(String username, String password) {
        AppUser u = username == null ? null : users.get(username.trim().toLowerCase(Locale.ROOT));
        if (u == null) {
            Passwords.hash("x", "x"); // temps de réponse comparable
            return null;
        }
        return Passwords.same(u.hash, Passwords.hash(u.salt, password == null ? "" : password)) ? u : null;
    }

    public synchronized Rider rider(int id) { return riders.get(id); }

    public synchronized String riderName(int id) {
        Rider r = riders.get(id);
        return r == null ? "" : r.name;
    }

    public synchronized boolean setSimulation(boolean on) {
        simulationOn = on;
        return simulationOn;
    }

    // ------------------------------------------------------------------ fiche médicale / QR

    public synchronized void updateMedical(int riderId, Medical m, boolean consentQr, boolean consentFleet) {
        Rider r = riders.get(riderId);
        if (r == null) return;
        r.medical.bloodGroup = m.bloodGroup;
        r.medical.allergies = m.allergies;
        r.medical.conditions = m.conditions;
        r.medical.medications = m.medications;
        r.medical.emergencyName = m.emergencyName;
        r.medical.emergencyPhone = m.emergencyPhone;
        r.consentQr = consentQr;
        r.consentFleetHealth = consentFleet;
    }

    /** Résolution du QR code. Chaque consultation est enregistrée (transparence pour le livreur). */
    public synchronized Rider findByToken(String token, boolean logScan) {
        for (Rider r : riders.values()) {
            if (Passwords.same(r.qrToken, token == null ? "" : token)) {
                if (logScan && r.consentQr) {
                    scans.computeIfAbsent(r.id, k -> new LinkedList<>()).addFirst(HOUR.format(Instant.now()));
                    while (scans.get(r.id).size() > 5) scans.get(r.id).removeLast();
                }
                return r;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ alertes

    private Alert findOpen(int riderId, Type type, String key) {
        for (Alert a : alerts) {
            if (a.riderId == riderId && a.type == type && a.isOpen() && (key == null || key.equals(a.key))) return a;
        }
        return null;
    }

    private Alert newAlert(Rider r, Type type, String key, State state, String message) {
        Alert a = new Alert(alertSeq++, r.id, type, key, state, System.currentTimeMillis(), message, r.lat, r.lon);
        alerts.add(a);
        return a;
    }

    public synchronized Alert triggerAccident(int riderId) {
        Rider r = riders.get(riderId);
        if (r == null) return null;
        Alert open = findOpen(riderId, Type.ACCIDENT, null);
        if (open != null) return open;
        Alert a = newAlert(r, Type.ACCIDENT, "accident", State.PENDING,
                "Choc détecté. Alerte envoyée dans 10 s sauf annulation par le livreur.");
        a.confirmAt = a.created + CANCEL_WINDOW_MS;
        return a;
    }

    public synchronized boolean cancelAccident(int alertId, int riderId) {
        for (Alert a : alerts) {
            if (a.id == alertId && a.riderId == riderId && a.type == Type.ACCIDENT && a.state == State.PENDING) {
                a.state = State.CANCELLED;
                a.message = "Fausse alerte annulée par le livreur.";
                return true;
            }
        }
        return false;
    }

    public synchronized boolean resolveAlert(int alertId) {
        for (Alert a : alerts) {
            if (a.id == alertId && a.isOpen()) {
                a.state = State.RESOLVED;
                return true;
            }
        }
        return false;
    }

    private void confirm(Alert a, Rider r) {
        a.state = State.CONFIRMED;
        a.message = "Accident confirmé. Secours et flotte prévenus.";
        a.log = "SMS envoyé à " + r.medical.emergencyName + " (" + r.medical.emergencyPhone + ") et aux secours : position "
                + String.format(Locale.ROOT, "%.5f, %.5f", a.lat, a.lon) + " (envoi simulé).";
        System.out.println("[ALERTE] " + r.name + " : " + a.log);
    }

    // ------------------------------------------------------------------ simulation et évaluation

    public synchronized void tick() {
        long now = System.currentTimeMillis();
        for (Rider r : riders.values()) {
            boolean live = now - r.lastTelemetry < 15_000;
            if (simulationOn && !live) simulate(r, now);
            evaluate(r);
        }
        for (Alert a : alerts) {
            if (a.state == State.PENDING && now >= a.confirmAt) confirm(a, riders.get(a.riderId));
        }
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private void simulate(Rider r, long now) {
        r.lastSeen = now;
        boolean crashed = findOpen(r.id, Type.ACCIDENT, null) != null;
        if (!crashed) {
            r.lat += (rnd.nextDouble() - 0.5) * 0.0006;
            r.lon += (rnd.nextDouble() - 0.5) * 0.0006;
        }
        Vitals v = r.vitals;
        if ("health".equals(r.scenario)) {
            r.hrTarget = 182;
            v.spo2 = Math.max(86, v.spo2 - 1);
        } else {
            if (crashed) r.hrTarget = 130;
            else if (rnd.nextInt(15) == 0) r.hrTarget = 78 + rnd.nextInt(40);
            if (v.spo2 < 96) v.spo2++;
            else v.spo2 = (int) clamp(v.spo2 + rnd.nextInt(3) - 1, 95, 99);
        }
        double next = v.hr + (r.hrTarget - v.hr) * 0.25 + rnd.nextGaussian() * 2;
        v.push((int) Math.round(clamp(next, 35, 210)));
        v.hoursOnRoad = Math.min(14, v.hoursOnRoad + 0.01);

        Map<String, Part> p = r.moto.parts;
        if ("engine".equals(r.scenario)) p.get("engine").value = Math.min(125, p.get("engine").value + 3);
        else p.get("engine").value = clamp(p.get("engine").value + (88 - p.get("engine").value) * 0.1 + rnd.nextGaussian() * 0.8, 60, 125);
        if ("brake".equals(r.scenario)) p.get("brakeFront").value = Math.min(95, p.get("brakeFront").value + 1.5);
        else p.get("brakeFront").value = Math.min(100, p.get("brakeFront").value + 0.003);
        p.get("brakeRear").value = Math.min(100, p.get("brakeRear").value + 0.002);
        p.get("chain").value = Math.min(100, p.get("chain").value + 0.004);
        p.get("tireFront").value = Math.max(0.5, p.get("tireFront").value - 0.0003);
        p.get("tireRear").value = Math.max(0.5, p.get("tireRear").value - 0.0003);
        p.get("battery").value = clamp(p.get("battery").value + rnd.nextGaussian() * 0.01, 11.0, 13.2);
    }

    private void evaluate(Rider r) {
        Alert health = findOpen(r.id, Type.HEALTH, "health");
        if (r.vitals.status() == Status.CRIT && health == null) {
            Alert a = newAlert(r, Type.HEALTH, "health", State.CONFIRMED,
                    "Indicateur de santé critique : " + r.vitals.reason() + " (FC " + r.vitals.hr + " bpm, SpO2 " + r.vitals.spo2 + " %).");
            a.log = "Le chef de flotte est prévenu. Indicateur à titre informatif, non médical.";
        } else if (r.vitals.status() != Status.CRIT && health != null) {
            health.state = State.RESOLVED;
        }
        for (Part p : r.moto.parts.values()) {
            String key = "part:" + p.id;
            Alert open = findOpen(r.id, Type.MAINTENANCE, key);
            Status st = p.status();
            if (st == Status.CRIT && open == null) {
                newAlert(r, Type.MAINTENANCE, key, State.CONFIRMED,
                        p.label + " : " + String.format(Locale.ROOT, "%.1f", p.value) + " " + p.unit + ". " + p.advice);
            } else if (st != Status.CRIT && open != null) {
                open.state = State.RESOLVED;
            }
        }
    }

    public synchronized void demo(String action, int riderId) {
        Rider r = riders.get(riderId);
        if (r == null) return;
        switch (action) {
            case "accident": triggerAccident(riderId); break;
            case "health": r.scenario = "health"; break;
            case "brake": r.scenario = "brake"; break;
            case "engine": r.scenario = "engine"; break;
            case "reset":
                r.scenario = "normal";
                r.hrTarget = 85;
                r.moto = new Moto(r.moto.model, r.moto.plate, r.moto.km);
                r.vitals = new Vitals();
                for (Alert a : alerts) if (a.riderId == riderId && a.isOpen()) a.state = State.RESOLVED;
                break;
            default: break;
        }
    }

    // ------------------------------------------------------------------ télémétrie réelle (ESP32)

    /** Retourne null si OK, sinon un message d'erreur. */
    public synchronized String applyTelemetry(Map<String, String> p) {
        int id;
        try {
            id = Integer.parseInt(p.getOrDefault("riderId", ""));
        } catch (NumberFormatException e) {
            return "riderId invalide";
        }
        Rider r = riders.get(id);
        if (r == null || !Passwords.same(r.deviceKey, p.getOrDefault("key", ""))) return "clé appareil invalide";
        try {
            for (Part part : r.moto.parts.values()) {
                if (p.containsKey(part.id)) part.value = Double.parseDouble(p.get(part.id));
            }
            if (p.containsKey("hr")) {
                int hr = Integer.parseInt(p.get("hr"));
                if (hr < 20 || hr > 260) return "fréquence cardiaque hors limites";
                r.vitals.push(hr);
            }
            if (p.containsKey("spo2")) {
                int s = Integer.parseInt(p.get("spo2"));
                if (s < 50 || s > 100) return "spo2 hors limites";
                r.vitals.spo2 = s;
            }
            if (p.containsKey("hours")) r.vitals.hoursOnRoad = Double.parseDouble(p.get("hours"));
            if (p.containsKey("lat")) r.lat = Double.parseDouble(p.get("lat"));
            if (p.containsKey("lon")) r.lon = Double.parseDouble(p.get("lon"));
        } catch (NumberFormatException e) {
            return "valeur numérique invalide";
        }
        r.lastTelemetry = System.currentTimeMillis();
        r.lastSeen = r.lastTelemetry;
        return null;
    }

    public synchronized String deviceAccident(Map<String, String> p) {
        int id;
        try {
            id = Integer.parseInt(p.getOrDefault("riderId", ""));
        } catch (NumberFormatException e) {
            return "riderId invalide";
        }
        Rider r = riders.get(id);
        if (r == null || !Passwords.same(r.deviceKey, p.getOrDefault("key", ""))) return "clé appareil invalide";
        triggerAccident(id);
        return null;
    }

    // ------------------------------------------------------------------ JSON

    private static String mapUrl(double lat, double lon) {
        return String.format(Locale.ROOT, "https://www.openstreetmap.org/?mlat=%.5f&mlon=%.5f#map=17/%.5f/%.5f", lat, lon, lat, lon);
    }

    private String alertJson(Alert a, long now) {
        Rider r = riders.get(a.riderId);
        Json.Obj o = Json.obj().put("id", a.id).put("riderId", a.riderId).put("riderName", r == null ? "" : r.name)
                .put("type", a.type.name()).put("state", a.state.name()).put("time", HOUR.format(Instant.ofEpochMilli(a.created)))
                .put("message", a.message).put("log", a.log).put("mapUrl", mapUrl(a.lat, a.lon));
        o.put("pendingSec", a.state == State.PENDING ? Math.max(0, (a.confirmAt - now + 999) / 1000) : 0);
        return o.build();
    }

    private String vitalsJson(Rider r, boolean showValues) {
        Vitals v = r.vitals;
        Json.Obj o = Json.obj().put("status", v.status().css()).put("reason", v.reason()).put("shared", showValues);
        if (showValues) {
            Json.Arr h = Json.arr();
            for (int x : v.history) h.add(x);
            o.put("hr", v.hr).put("spo2", v.spo2).put("hours", v.hoursOnRoad).raw("history", h.build());
        }
        return o.build();
    }

    private String partsJson(Rider r) {
        Json.Arr arr = Json.arr();
        for (Part p : r.moto.parts.values()) {
            Status s = p.status();
            Json.Obj o = Json.obj().put("id", p.id).put("label", p.label).put("unit", p.unit).put("value", p.value)
                    .put("status", s.css()).put("advice", s == Status.OK ? "" : p.advice);
            arr.raw(o.build());
        }
        return arr.build();
    }

    public synchronized String riderJson(int id, boolean chefView) {
        Rider r = riders.get(id);
        if (r == null) return null;
        long now = System.currentTimeMillis();
        boolean show = !chefView || r.consentFleetHealth;
        Json.Obj o = Json.obj().put("id", r.id).put("name", r.name).put("plate", r.moto.plate).put("model", r.moto.model)
                .put("km", r.moto.km).put("lat", r.lat).put("lon", r.lon).put("lastSeenSec", (now - r.lastSeen) / 1000)
                .put("status", r.status().css()).put("motoStatus", r.moto.status().css())
                .put("live", now - r.lastTelemetry < 15_000)
                .put("consentQr", r.consentQr).put("consentFleet", r.consentFleetHealth)
                .raw("vitals", vitalsJson(r, show)).raw("parts", partsJson(r));
        if (!chefView) {
            o.put("emergencyUrl", baseUrl + "/emergency/" + r.qrToken).put("deviceKey", r.deviceKey);
            Json.Arr sc = Json.arr();
            for (String s : scans.getOrDefault(r.id, new LinkedList<>())) sc.raw(Json.q(s));
            o.raw("scans", sc.build());
        }
        Json.Arr al = Json.arr();
        int n = 0;
        for (int i = alerts.size() - 1; i >= 0 && n < 8; i--) {
            Alert a = alerts.get(i);
            if (a.riderId == id) {
                al.raw(alertJson(a, now));
                n++;
            }
        }
        o.raw("alerts", al.build());
        return o.build();
    }

    public synchronized String fleetJson() {
        long now = System.currentTimeMillis();
        Json.Arr rs = Json.arr();
        int crit = 0, warn = 0;
        for (Rider r : riders.values()) {
            Status s = r.status();
            if (s == Status.CRIT) crit++;
            else if (s == Status.WARN) warn++;
            boolean show = r.consentFleetHealth;
            Json.Obj o = Json.obj().put("id", r.id).put("name", r.name).put("plate", r.moto.plate).put("model", r.moto.model)
                    .put("lat", r.lat).put("lon", r.lon).put("lastSeenSec", (now - r.lastSeen) / 1000)
                    .put("status", s.css()).put("motoStatus", r.moto.status().css())
                    .put("healthStatus", r.vitals.status().css()).put("healthReason", r.vitals.reason())
                    .put("shared", show);
            if (show) o.put("hr", r.vitals.hr).put("spo2", r.vitals.spo2);
            int issues = 0;
            String worst = "";
            for (Part p : r.moto.parts.values()) {
                if (p.status() != Status.OK) {
                    issues++;
                    if (worst.isEmpty() || p.status() == Status.CRIT) worst = p.label;
                }
            }
            o.put("issues", issues).put("worstPart", worst);
            rs.raw(o.build());
        }
        Json.Arr as = Json.arr();
        int n = 0, open = 0;
        for (Alert a : alerts) if (a.isOpen()) open++;
        for (int i = alerts.size() - 1; i >= 0 && n < 25; i--, n++) as.raw(alertJson(alerts.get(i), now));
        return Json.obj().raw("riders", rs.build()).raw("alerts", as.build()).put("critical", crit).put("warning", warn)
                .put("openAlerts", open).put("total", riders.size()).build();
    }
}
