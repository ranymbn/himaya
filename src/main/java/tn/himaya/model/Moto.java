package tn.himaya.model;

import java.util.LinkedHashMap;
import java.util.Map;

/** Jumeau numérique d'une moto : un ensemble d'éléments surveillés par des capteurs. */
public class Moto {
    public final String model;
    public final String plate;
    public int km;
    public final Map<String, Part> parts = new LinkedHashMap<>();

    public Moto(String model, String plate, int km) {
        this.model = model;
        this.plate = plate;
        this.km = km;
        add(new Part("brakeFront", "Plaquettes de frein avant", "% d'usure", true, 70, 85, 35,
                "Remplacer les plaquettes avant avant la prochaine tournée."));
        add(new Part("brakeRear", "Plaquettes de frein arrière", "% d'usure", true, 70, 85, 30,
                "Remplacer les plaquettes arrière."));
        add(new Part("tireFront", "Pression pneu avant", "bar", false, 1.8, 1.5, 2.2,
                "Gonfler le pneu avant à la pression recommandée et chercher une fuite."));
        add(new Part("tireRear", "Pression pneu arrière", "bar", false, 1.9, 1.6, 2.4,
                "Gonfler le pneu arrière à la pression recommandée et chercher une fuite."));
        add(new Part("chain", "Usure de la chaîne", "% d'usure", true, 60, 80, 25,
                "Graisser, régler ou remplacer la chaîne."));
        add(new Part("engine", "Température moteur", "°C", true, 105, 115, 88,
                "Arrêter la moto, laisser refroidir, vérifier ventilation et refroidissement."));
        add(new Part("battery", "Tension de la batterie", "V", false, 12.0, 11.5, 12.7,
                "Faire contrôler la batterie et le circuit de charge."));
        add(new Part("oil", "Niveau d'huile", "%", false, 40, 25, 70,
                "Compléter ou vidanger l'huile."));
    }

    private void add(Part p) {
        parts.put(p.id, p);
    }

    public Status status() {
        Status s = Status.OK;
        for (Part p : parts.values()) s = Status.worst(s, p.status());
        return s;
    }
}
