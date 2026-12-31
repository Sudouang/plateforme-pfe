package td.insta.pfe.sujet;

import java.util.List;

/** Les sujets à comparer (US-57). Ni score, qui serait mal compris, ni nom d'étudiant. */
public final class SujetsProchesDtos {

    private SujetsProchesDtos() {
    }

    public enum Situation {
        /** Année passée : un projet a pris ce sujet. */
        REALISE,
        /** Année passée : aucun projet ne l'a pris ; le proposer à nouveau est normal. */
        JAMAIS_REALISE,
        /** Année active : un projet le réalise. */
        ATTRIBUE,
        /** Année active : validé. */
        PROPOSE,
        /** Année active : attend une décision. */
        EN_ATTENTE,
        /** Une autre ligne du même fichier Excel. */
        MEME_FICHIER
    }

    /**
     * @param id null pour une ligne de fichier
     * @param ligne le numéro de cette ligne, sinon null
     * @param filieres leurs codes
     * @param mots les mots en commun qui comptent le plus
     */
    public record SujetProche(Long id, Integer ligne, String titre, String annee, List<String> filieres,
            Situation situation, List<String> mots) {
    }

    /** Les plus proches d'abord ; {@code total} compte aussi ceux qui ne sont pas envoyés. */
    public record Groupe(int total, List<SujetProche> sujets) {
    }

    /** Un sujet et ceux qui lui ressemblent, l'année active à part. */
    public record Comparaison(Groupe passes, Groupe annee, Groupe fichier) {

        int total() {
            return passes.total() + annee.total() + fichier.total();
        }
    }

    public record NombreProches(Long sujetId, int nombre) {
    }

    public record LigneComparee(int ligne, Comparaison comparaison) {
    }
}
