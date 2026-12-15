package td.insta.pfe.sujet;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

/**
 * Colonnes du fichier Excel des sujets (US-18). L'export emploie ces intitulés, que l'import
 * reconnaît : un export corrigé peut être réimporté tel quel. L'import accepte aussi quelques
 * variantes, comparées sans accents, espaces ni casse.
 */
enum ColonneSujet {
    TITRE("Titre", true, "titre", "intitule", "intituledusujet", "sujet"),
    ENCADRANT("Encadrant (e-mail)", true, "encadrantemail", "emailencadrant", "emaildelencadrant",
            "courrielencadrant", "encadrant"),
    DOMAINE("Domaine", true, "domaine"),
    ETUDIANTS("Étudiants", true, "etudiants", "nbetudiants", "nombredetudiants", "nombreetudiants"),
    FILIERES("Filières", true, "filieres", "filiere", "codesfilieres", "codesdesfilieres"),
    TECHNOLOGIES("Technologies", false, "technologies", "technologie"),
    DESCRIPTION("Description", true, "description"),
    OBJECTIFS("Objectifs", true, "objectifs", "objectif"),
    PREREQUIS("Prérequis", false, "prerequis");

    private static final String FACULTATIF = "facultatif";

    final String intitule;
    final boolean obligatoire;
    private final Set<String> variantes;

    ColonneSujet(String intitule, boolean obligatoire, String... variantes) {
        this.intitule = intitule;
        this.obligatoire = obligatoire;
        this.variantes = Set.of(variantes);
    }

    /** L'export et le modèle ajoutent « (facultatif) » aux colonnes facultatives : on l'ignore. */
    boolean reconnait(String intitule) {
        String simple = simplifier(intitule);
        if (simple.endsWith(FACULTATIF)) {
            simple = simple.substring(0, simple.length() - FACULTATIF.length());
        }
        return variantes.contains(simple);
    }

    /** « Encadrant (e-mail) » → « encadrantemail » : sans accents, espaces, ponctuation ni casse. */
    static String simplifier(String intitule) {
        String decompose = Normalizer.normalize(intitule == null ? "" : intitule, Normalizer.Form.NFD)
                .toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(decompose.length());
        for (char c : decompose.toCharArray()) {
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
