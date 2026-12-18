package tn.himaya.model;

/** Niveau de gravité d'un indicateur. */
public enum Status {
    OK, WARN, CRIT;

    public static Status worst(Status a, Status b) {
        return a.ordinal() >= b.ordinal() ? a : b;
    }

    public String css() {
        return name().toLowerCase();
    }
}
