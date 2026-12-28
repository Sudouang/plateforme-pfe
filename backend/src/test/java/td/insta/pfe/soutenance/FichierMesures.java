package td.insta.pfe.soutenance;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Le CSV des mesures longues de l'US-47, écrit ligne par ligne : chaque ligne est sur le disque dès
 * qu'elle est mesurée, et une mesure coupée reprend sans refaire les lignes déjà écrites. Les lignes
 * qui commencent par {@code #} décrivent les conditions de chaque session ; la première ligne sans
 * {@code #} donne les colonnes, séparées par des points-virgules.
 */
final class FichierMesures {

    private final Path chemin;
    private final List<String> colonnes;
    private final List<String> cle;
    private final int session;
    private final Set<String> faites = new HashSet<>();
    private final List<String> conditions = new ArrayList<>();

    /**
     * @param colonnes les colonnes du CSV, dans l'ordre
     * @param cle les colonnes qui désignent une mesure : une ligne déjà écrite avec la même clé n'est
     *        pas refaite
     */
    FichierMesures(Path chemin, List<String> colonnes, List<String> cle) {
        this.chemin = chemin;
        this.colonnes = List.copyOf(colonnes);
        this.cle = List.copyOf(cle);
        if (!this.colonnes.containsAll(this.cle) || this.colonnes.contains("session")) {
            throw new IllegalArgumentException("La clé doit être faite de colonnes du fichier, sans « session ».");
        }
        this.session = lire() + 1;
    }

    /** Lit le fichier existant : ses mesures faites, ses conditions ; rend le numéro de la dernière session. */
    private int lire() {
        if (!Files.exists(chemin)) {
            return 0;
        }
        List<String> lignes = lignes();
        int derniere = 0;
        List<String> entete = null;
        for (String ligne : lignes) {
            if (ligne.startsWith("# session ")) {
                derniere = Integer.parseInt(ligne.substring("# session ".length()).split(" ", 2)[0]);
            }
            if (ligne.startsWith("#")) {
                conditions.add(ligne);
            } else if (entete == null) {
                entete = List.of(ligne.split(";", -1));
                if (!entete.equals(entetes())) {
                    throw new IllegalStateException("Colonnes différentes dans " + chemin + " : " + entete);
                }
            } else if (!ligne.isBlank()) {
                faites.add(cleDe(List.of(ligne.split(";", -1)), entete));
            }
        }
        return derniere;
    }

    private List<String> lignes() {
        try {
            return Files.readAllLines(chemin, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private List<String> entetes() {
        List<String> toutes = new ArrayList<>();
        toutes.add("session");
        toutes.addAll(colonnes);
        return toutes;
    }

    private String cleDe(List<String> valeurs, List<String> noms) {
        StringBuilder sb = new StringBuilder();
        for (String c : cle) {
            sb.append(valeurs.get(noms.indexOf(c))).append('|');
        }
        return sb.toString();
    }

    /** Numéro de cette session : 1 pour un nouveau fichier, puis un de plus à chaque reprise. */
    int session() {
        return session;
    }

    /** Les lignes de conditions ({@code #}) des sessions précédentes. */
    List<String> conditions() {
        return List.copyOf(conditions);
    }

    /** Vrai si une ligne de cette clé est déjà écrite, dans cette session ou une précédente. */
    boolean faite(List<String> valeursDeLaCle) {
        return faites.contains(String.join("|", valeursDeLaCle) + "|");
    }

    /** Ouvre la session : crée le fichier avec ses colonnes si besoin, puis écrit ses conditions. */
    void commencer(List<String> conditionsDeLaSession) {
        List<String> aEcrire = new ArrayList<>();
        aEcrire.add("# session " + session + " " + String.join(" ; ", conditionsDeLaSession));
        if (!Files.exists(chemin)) {
            aEcrire.add(String.join(";", entetes()));
        }
        ajouter(aEcrire);
    }

    /** Écrit une ligne tout de suite, dans l'ordre des colonnes. */
    void ecrire(List<String> valeurs) {
        if (valeurs.size() != colonnes.size()) {
            throw new IllegalArgumentException(colonnes.size() + " valeurs attendues, " + valeurs.size() + " reçues.");
        }
        if (valeurs.stream().anyMatch(v -> v.contains(";") || v.contains("\n"))) {
            throw new IllegalArgumentException("Une valeur contient « ; » ou un saut de ligne : " + valeurs);
        }
        List<String> ligne = new ArrayList<>();
        ligne.add(String.valueOf(session));
        ligne.addAll(valeurs);
        ajouter(List.of(String.join(";", ligne)));
        faites.add(cleDe(valeurs, colonnes));
    }

    private void ajouter(List<String> lignes) {
        try {
            Files.createDirectories(chemin.toAbsolutePath().getParent());
            Files.write(chemin, lignes, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND,
                    StandardOpenOption.WRITE, StandardOpenOption.SYNC);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
