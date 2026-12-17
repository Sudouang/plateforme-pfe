package td.insta.pfe.livrable;

import java.time.Instant;

import td.insta.pfe.utilisateur.Utilisateur;

/** Livrables des projets (US-27) et leur relecture (US-29). */
public final class LivrableDtos {

    private LivrableDtos() {
    }

    /**
     * Une version déposée ; « enRetard » quand elle arrive après la date limite du jalon. Statut,
     * commentaire, auteur et date de la relecture de l'encadrant (US-29) ; les trois derniers sont
     * nuls tant que la version attend sa relecture.
     */
    public record LivrableVue(Long id, Long jalonId, int version, String nomFichier, Format format, long taille,
            String deposePar, Instant deposeLe, boolean enRetard, StatutRelecture statut, String commentaire,
            String reluPar, Instant reluLe) {

        public static LivrableVue de(Livrable l) {
            return new LivrableVue(l.getId(), l.getJalon().getId(), l.getVersion(), l.getNomFichier(), l.getFormat(),
                    l.getTaille(), nom(l.getDeposePar()), l.getDeposeLe(), l.isEnRetard(), l.getStatut(),
                    l.getCommentaire(), l.getReluPar() == null ? null : nom(l.getReluPar()), l.getReluLe());
        }

        private static String nom(Utilisateur u) {
            return u.getPrenom() + " " + u.getNom();
        }
    }

    /** Statut posé par l'encadrant ; le commentaire est obligatoire pour « à revoir ». */
    public record DemandeRelecture(StatutRelecture statut, String commentaire) {
    }

    /** Relecture d'une version, annoncée à un membre du groupe. */
    public record LivrableRelu(String email, String prenom, String encadrant, String projet, String jalon,
            int version, String nomFichier, StatutRelecture statut, String commentaire) {
    }

    /**
     * Dépôt d'un livrable, annoncé à l'encadrant (« encadrant » vrai) ou au camarade de binôme.
     */
    public record LivrableDepose(String email, String prenom, boolean encadrant, String auteur, String projet,
            String jalon, int version, String nomFichier, boolean enRetard) {
    }
}
