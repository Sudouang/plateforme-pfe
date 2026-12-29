package td.insta.pfe.annee;

import java.util.List;

/**
 * Contrôle d'une année avant son archivage ou un changement d'année active (US-54). Chaque
 * fonctionnalité fournit le sien, pour que ce paquet ne dépende d'aucune d'elles.
 */
public interface ControleAnnee {

    /** Seulement les constats qui concernent au moins un élément. Lectures seules : aucun verrou n'est pris. */
    List<ConstatAnnee> constats(AnneeUniversitaire annee, Long administrateurId);
}
