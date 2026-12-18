package tn.himaya.model;

/** Un élément surveillé de la moto (frein, pneu, chaîne...). Seuils de démonstration, à calibrer par modèle. */
public class Part {
    public final String id;
    public final String label;
    public final String unit;
    public final String advice;
    public final boolean highIsBad;
    public final double warn;
    public final double crit;
    public double value;

    public Part(String id, String label, String unit, boolean highIsBad, double warn, double crit, double value, String advice) {
        this.id = id;
        this.label = label;
        this.unit = unit;
        this.highIsBad = highIsBad;
        this.warn = warn;
        this.crit = crit;
        this.value = value;
        this.advice = advice;
    }

    public Status status() {
        if (highIsBad) {
            if (value >= crit) return Status.CRIT;
            if (value >= warn) return Status.WARN;
        } else {
            if (value <= crit) return Status.CRIT;
            if (value <= warn) return Status.WARN;
        }
        return Status.OK;
    }
}
