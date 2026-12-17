package td.insta.pfe.livrable;

import java.time.Instant;

/** Livrables des projets (US-27). */
public final class LivrableDtos {

    private LivrableDtos() {
    }

    /** Une version déposée ; « enRetard » quand elle arrive après la date limite du jalon. */
    public record LivrableVue(Long id, Long jalonId, int version, String nomFichier, Format format, long taille,
            String deposePar, Instant deposeLe, boolean enRetard) {

        public static LivrableVue de(Livrable l) {
            return new LivrableVue(l.getId(), l.getJalon().getId(), l.getVersion(), l.getNomFichier(), l.getFormat(),
                    l.getTaille(), l.getDeposePar().getPrenom() + " " + l.getDeposePar().getNom(), l.getDeposeLe(),
                    l.isEnRetard());
        }
    }

    /**
     * Dépôt d'un livrable, annoncé à l'encadrant (« encadrant » vrai) ou au camarade de binôme.
     */
    public record LivrableDepose(String email, String prenom, boolean encadrant, String auteur, String projet,
            String jalon, int version, String nomFichier, boolean enRetard) {
    }
}
