package tn.himaya.model;

public class Alert {
    public enum Type { ACCIDENT, HEALTH, MAINTENANCE }
    public enum State { PENDING, CONFIRMED, CANCELLED, RESOLVED }

    public final int id;
    public final int riderId;
    public final Type type;
    public final String key;
    public State state;
    public final long created;
    public long confirmAt;
    public String message;
    public String log = "";
    public double lat;
    public double lon;

    public Alert(int id, int riderId, Type type, String key, State state, long created, String message, double lat, double lon) {
        this.id = id;
        this.riderId = riderId;
        this.type = type;
        this.key = key;
        this.state = state;
        this.created = created;
        this.message = message;
        this.lat = lat;
        this.lon = lon;
    }

    public boolean isOpen() {
        return state == State.PENDING || state == State.CONFIRMED;
    }
}
