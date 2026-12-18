package tn.himaya.model;

import java.util.LinkedList;

/** Indicateurs du livreur. Indicatif seulement : ce n'est pas un dispositif médical. */
public class Vitals {
    public int hr = 82;
    public int spo2 = 98;
    public double hoursOnRoad = 3.0;
    public final LinkedList<Integer> history = new LinkedList<>();

    public Vitals() {
        for (int i = 0; i < 30; i++) history.add(hr);
    }

    public void push(int value) {
        hr = value;
        history.add(value);
        while (history.size() > 40) history.removeFirst();
    }

    public Status status() {
        Status s = Status.OK;
        if (hr >= 175 || hr <= 40 || spo2 <= 90 || hoursOnRoad >= 12) s = Status.CRIT;
        else if (hr >= 150 || hr <= 50 || spo2 <= 94 || hoursOnRoad >= 9) s = Status.WARN;
        return s;
    }

    public String reason() {
        if (hr >= 150) return "Fréquence cardiaque élevée";
        if (hr <= 50) return "Fréquence cardiaque basse";
        if (spo2 <= 94) return "Saturation en oxygène basse";
        if (hoursOnRoad >= 9) return "Longue durée sur la route (fatigue)";
        return "";
    }
}
