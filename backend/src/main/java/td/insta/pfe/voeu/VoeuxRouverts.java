package td.insta.pfe.voeu;

/**
 * Une date limite passée est repoussée : les vœux de la filière rouvrent et une affectation déjà
 * lancée ne vaut plus (US-23). L'auteur est la personne qui change la date (US-55). Publié pendant la
 * transaction, pour que l'affectation s'efface avec.
 */
public record VoeuxRouverts(Long filiereId, Long anneeId, Long auteurId) {
}
