package td.insta.pfe.evaluation;

/** Une ligne vérifiée de la grille à enregistrer ; sans id, le critère est nouveau (US-49). */
public record LigneGrille(Long id, String libelle, int ponderation) {
}
