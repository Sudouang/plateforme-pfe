package td.insta.pfe.voeu;

/**
 * Une date limite passée est repoussée : les vœux de la filière rouvrent et une affectation déjà
 * lancée ne vaut plus (US-23). Publié pendant la transaction, pour que l'affectation s'efface avec.
 */
public record VoeuxRouverts(Long filiereId, Long anneeId) {
}
