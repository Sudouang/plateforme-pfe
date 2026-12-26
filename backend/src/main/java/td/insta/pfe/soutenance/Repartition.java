package td.insta.pfe.soutenance;

import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Répartition des créneaux de la période d'une soutenance non placée selon ce qui bloque chacun
 * (US-43) : la somme des nombres est toujours le nombre de créneaux de la période.
 *
 * @param creneaux nombre de créneaux par blocage ; un blocage absent compte zéro
 */
public record Repartition(Map<Blocage, Integer> creneaux) {

    public Repartition {
        EnumMap<Blocage, Integer> copie = new EnumMap<>(Blocage.class);
        creneaux.forEach((blocage, nombre) -> {
            if (nombre > 0) {
                copie.put(blocage, nombre);
            }
        });
        creneaux = Collections.unmodifiableMap(copie);
    }

    public int total() {
        return creneaux.values().stream().mapToInt(Integer::intValue).sum();
    }

    public int nombre(Blocage blocage) {
        return creneaux.getOrDefault(blocage, 0);
    }

    /**
     * Le blocage le plus fréquent, sans compter les créneaux libres ; à égalité, celui qui vient le
     * premier dans l'ordre des tests. {@code null} si tous les créneaux sont libres.
     */
    public Blocage principal() {
        return creneaux.keySet().stream().filter(b -> b != Blocage.LIBRE).min(ordre()).orElse(null);
    }

    /** Du plus fréquent au moins fréquent, puis dans l'ordre des tests. */
    private Comparator<Blocage> ordre() {
        return Comparator.comparingInt(this::nombre).reversed().thenComparing(Comparator.naturalOrder());
    }

    /** « Sur 20 créneaux : encadrant indisponible sur 19, jurés autorisés disponibles insuffisants sur 1. » */
    public String texte() {
        int total = total();
        return "Sur " + total + " créneau" + (total > 1 ? "x" : "") + " : "
                + creneaux.keySet().stream().sorted(ordre()).map(b -> b.libelle() + " sur " + nombre(b))
                        .collect(Collectors.joining(", "))
                + ".";
    }

    /** Forme enregistrée en base : « ENCADRANT_INDISPONIBLE:19,JURES_INSUFFISANTS:1 ». */
    String encoder() {
        return creneaux.entrySet().stream().map(e -> e.getKey().name() + ":" + e.getValue())
                .collect(Collectors.joining(","));
    }

    static Repartition decoder(String texte) {
        Map<Blocage, Integer> creneaux = new EnumMap<>(Blocage.class);
        if (!texte.isBlank()) {
            Arrays.stream(texte.split(",")).map(paire -> paire.split(":"))
                    .forEach(p -> creneaux.put(Blocage.valueOf(p[0]), Integer.parseInt(p[1])));
        }
        return new Repartition(creneaux);
    }
}
