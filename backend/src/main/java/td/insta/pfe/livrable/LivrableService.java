package td.insta.pfe.livrable;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.MembreGroupe;
import td.insta.pfe.jalon.Jalon;
import td.insta.pfe.jalon.JalonRepository;
import td.insta.pfe.livrable.LivrableDtos.DemandeRelecture;
import td.insta.pfe.livrable.LivrableDtos.LivrableDepose;
import td.insta.pfe.livrable.LivrableDtos.LivrableRelu;
import td.insta.pfe.livrable.LivrableDtos.LivrableVue;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.stockage.Stockage;
import td.insta.pfe.sujet.ExportSujetsService.Fichier;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Dépôt des livrables (US-27). Un membre du groupe dépose, pour un jalon de sa filière, un PDF ou
 * un ZIP de 20 Mo au plus ; chaque dépôt crée une nouvelle version. Après la date limite, le dépôt
 * reste possible mais compte en retard. L'encadrant et le camarade de binôme sont prévenus.
 * L'encadrant relit ensuite chaque version (US-29).
 */
@Service
@Transactional
public class LivrableService {

    /** BNF-02 : 20 Mo au plus par livrable. */
    public static final long TAILLE_MAX = 20L * 1024 * 1024;

    /** Longueur maximale du commentaire de relecture (US-29). */
    public static final int COMMENTAIRE_MAX = 2000;

    private final LivrableRepository livrables;
    private final JalonRepository jalons;
    private final GroupeRepository groupes;
    private final ProjetRepository projets;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;
    private final Stockage stockage;
    private final ApplicationEventPublisher evenements;

    public LivrableService(LivrableRepository livrables, JalonRepository jalons, GroupeRepository groupes,
            ProjetRepository projets, AnneeUniversitaireRepository annees, UtilisateurRepository utilisateurs,
            Stockage stockage, ApplicationEventPublisher evenements) {
        this.livrables = livrables;
        this.jalons = jalons;
        this.groupes = groupes;
        this.projets = projets;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
        this.stockage = stockage;
        this.evenements = evenements;
    }

    /** Un fichier à télécharger et son format. */
    public record Telechargement(Fichier fichier, Format format) {
    }

    public LivrableVue deposer(Long etudiantId, Long jalonId, String nomEncode, InputStream flux) {
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(
                HttpStatus.CONFLICT, "Aucune année universitaire n'est active."));
        Groupe groupe = groupes.deLEtudiant(etudiantId, annee.getId()).orElseThrow(LivrableService::sansProjet);
        Projet projet = projets.findByGroupeId(groupe.getId()).orElseThrow(LivrableService::sansProjet);
        Jalon jalon = jalons.findById(jalonId)
                .filter(j -> j.getAnnee().getId().equals(annee.getId())
                        && j.getFiliere().getId().equals(groupe.getFiliere().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Jalon introuvable."));

        String nom = nomFichier(decode(nomEncode));
        byte[] contenu = contenu(flux);
        Format format = Format.de(nom, contenu).orElseThrow(() -> formatRefuse(nom));
        Utilisateur auteur = utilisateurs.findById(etudiantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));

        int version = livrables.derniereVersion(projet.getId(), jalon.getId()) + 1;
        String cle = "annee-" + annee.getId() + "/projet-" + projet.getId() + "/jalon-" + jalon.getId() + "/v"
                + version + "-" + UUID.randomUUID() + format.getExtension();
        Livrable livrable = livrables.saveAndFlush(new Livrable(projet, jalon, version, nom, format, contenu.length,
                cle, auteur));
        // Fichier rangé après l'écriture en base : si le stockage échoue, la transaction est annulée.
        stockage.ranger(cle, contenu, format.getTypeMime());
        prevenir(livrable, groupe, auteur);
        return LivrableVue.de(livrable);
    }

    private void prevenir(Livrable l, Groupe groupe, Utilisateur auteur) {
        String nomAuteur = auteur.getPrenom() + " " + auteur.getNom();
        String titre = l.getProjet().getSujet().getTitre();
        Utilisateur encadrant = l.getProjet().getEncadrant();
        if (encadrant.isActif()) {
            evenements.publishEvent(new LivrableDepose(encadrant.getEmail(), encadrant.getPrenom(), true, nomAuteur,
                    titre, l.getJalon().getNom(), l.getVersion(), l.getNomFichier(), l.isEnRetard()));
        }
        groupe.getMembres().stream().map(MembreGroupe::getEtudiant)
                .filter(e -> !e.getId().equals(auteur.getId()) && e.isActif())
                .forEach(e -> evenements.publishEvent(new LivrableDepose(e.getEmail(), e.getPrenom(), false,
                        nomAuteur, titre, l.getJalon().getNom(), l.getVersion(), l.getNomFichier(), l.isEnRetard())));
    }

    /**
     * US-29 : l'encadrant du projet marque la dernière version d'un jalon « à revoir » (commentaire
     * obligatoire) ou « validée » (commentaire facultatif). Il peut corriger son statut tant
     * qu'aucune version plus récente n'est déposée. Chaque membre actif du groupe est prévenu,
     * sauf si rien n'a changé.
     */
    public LivrableVue relire(Long encadrantId, Long livrableId, DemandeRelecture demande) {
        Utilisateur encadrant = utilisateurs.findById(encadrantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        Livrable l = livrables.findById(livrableId).filter(x -> autorise(encadrant, x.getProjet()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Livrable introuvable."));
        if (!l.getProjet().getEncadrant().getId().equals(encadrantId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Seul l'encadrant du projet relit ses livrables.");
        }
        StatutRelecture statut = demande == null ? null : demande.statut();
        if (statut == null || statut == StatutRelecture.EN_ATTENTE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choisissez « à revoir » ou « validé ».");
        }
        String commentaire = demande.commentaire() == null || demande.commentaire().isBlank() ? null
                : demande.commentaire().strip();
        if (statut == StatutRelecture.A_REVOIR && commentaire == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Expliquez dans le commentaire ce qu'il faut revoir.");
        }
        if (commentaire != null && commentaire.length() > COMMENTAIRE_MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le commentaire dépasse " + COMMENTAIRE_MAX + " caractères.");
        }
        if (!l.getJalon().getAnnee().isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ce livrable appartient à une année universitaire close.");
        }
        if (livrables.derniereVersion(l.getProjet().getId(), l.getJalon().getId()) != l.getVersion()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Une version plus récente a été déposée : relisez-la à la place de celle-ci.");
        }
        if (l.relire(statut, commentaire, encadrant)) {
            String nomEncadrant = encadrant.getPrenom() + " " + encadrant.getNom();
            l.getProjet().getGroupe().getMembres().stream().map(MembreGroupe::getEtudiant)
                    .filter(Utilisateur::isActif)
                    .forEach(e -> evenements.publishEvent(new LivrableRelu(e.getEmail(), e.getPrenom(),
                            nomEncadrant, l.getProjet().getSujet().getTitre(), l.getJalon().getNom(),
                            l.getVersion(), l.getNomFichier(), statut, commentaire)));
        }
        return LivrableVue.de(l);
    }

    /**
     * Le fichier d'une version, pour les membres du groupe, l'encadrant du projet, le responsable de
     * la filière et l'administrateur ; introuvable pour les autres.
     */
    @Transactional(readOnly = true)
    public Telechargement telecharger(Long utilisateurId, Long livrableId) {
        Utilisateur u = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        Livrable l = livrables.findById(livrableId).filter(x -> autorise(u, x.getProjet()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Livrable introuvable."));
        return new Telechargement(new Fichier(l.getNomFichier(), stockage.lire(l.getCleStockage())), l.getFormat());
    }

    private static boolean autorise(Utilisateur u, Projet p) {
        Groupe g = p.getGroupe();
        Utilisateur responsable = g.getFiliere().getResponsable();
        return u.getRole() == Role.ADMINISTRATEUR
                || p.getEncadrant().getId().equals(u.getId())
                || responsable != null && responsable.getId().equals(u.getId())
                || g.getMembres().stream().anyMatch(m -> m.getEtudiant().getId().equals(u.getId()));
    }

    /** Toutes les versions déposées pour ces projets (page « Jalons »). */
    @Transactional(readOnly = true)
    public List<LivrableVue> deposes(List<Long> projetIds) {
        if (projetIds.isEmpty()) {
            return List.of();
        }
        return livrables.findByProjetIdInOrderByJalonDateLimiteAscVersionDesc(projetIds).stream()
                .map(LivrableVue::de).toList();
    }

    /** Nom affiché et téléchargé : sans chemin ni caractères de contrôle, 255 caractères au plus. */
    static String nomFichier(String original) {
        String nom = original == null ? "" : original.replace('\\', '/');
        nom = nom.substring(nom.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", "").strip();
        if (nom.length() > 255) {
            int point = nom.lastIndexOf('.');
            String extension = point > 0 && nom.length() - point <= 10 ? nom.substring(point) : "";
            nom = nom.substring(0, 255 - extension.length()) + extension;
        }
        return nom.isEmpty() ? "livrable" : nom;
    }

    private static String decode(String nomEncode) {
        if (nomEncode == null) {
            return null;
        }
        try {
            return URLDecoder.decode(nomEncode, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le nom du fichier est mal encodé.", e);
        }
    }

    /** Lit au plus 20 Mo et un octet : au-delà, le dépôt est refusé sans garder le reste en mémoire. */
    private static byte[] contenu(InputStream flux) {
        byte[] contenu;
        try {
            contenu = flux.readNBytes((int) TAILLE_MAX + 1);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le fichier n'a pas pu être lu.", e);
        }
        if (contenu.length == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le fichier est vide.");
        }
        if (contenu.length > TAILLE_MAX) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Le fichier dépasse 20 Mo.");
        }
        return contenu;
    }

    private static ResponseStatusException formatRefuse(String nom) {
        String minuscule = nom.toLowerCase(Locale.ROOT);
        String message = minuscule.endsWith(".pdf") || minuscule.endsWith(".zip")
                ? "Le contenu de « " + nom + " » ne correspond pas à son extension : déposez un vrai PDF ou ZIP."
                : "Seuls les fichiers PDF ou ZIP sont acceptés.";
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException sansProjet() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "Vous n'avez pas encore de sujet affecté : vous déposerez vos livrables une fois l'affectation "
                        + "publiée.");
    }
}
