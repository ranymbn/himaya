package tn.himaya.model;

public class Rider {
    public final int id;
    public final String name;
    public final String deviceKey;
    public final String qrToken;
    public Moto moto;
    public Vitals vitals = new Vitals();
    public final Medical medical = new Medical();
    public double lat;
    public double lon;
    public boolean consentQr = true;
    public boolean consentFleetHealth = true;
    public long lastSeen = System.currentTimeMillis();
    public long lastTelemetry = 0;
    public String scenario = "normal";
    public double hrTarget = 85;

    public Rider(int id, String name, String deviceKey, String qrToken, Moto moto, double lat, double lon) {
        this.id = id;
        this.name = name;
        this.deviceKey = deviceKey;
        this.qrToken = qrToken;
        this.moto = moto;
        this.lat = lat;
        this.lon = lon;
    }

    public Status status() {
        return Status.worst(vitals.status(), moto.status());
    }
}
