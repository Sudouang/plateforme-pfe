package td.insta.pfe.sujet;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Utilisateur;

/** Objets échangés pour les sujets (US-14 à US-19). */
public final class SujetDtos {

    static final int MAX_TECHNOLOGIES = 10;

    private SujetDtos() {
    }

    public record DemandeSujet(
            @NotBlank @Size(max = 200) String titre,
            @NotBlank @Size(max = 5000) String description,
            @NotBlank @Size(max = 3000) String objectifs,
            @Size(max = 2000) String prerequis,
            @NotBlank @Size(max = 100) String domaine,
            @NotNull @Min(1) @Max(2) Integer nbEtudiants,
            @NotEmpty Set<@NotNull Long> filiereIds,
            @Size(max = MAX_TECHNOLOGIES) List<@NotBlank @Size(max = 40) String> technologies) {
    }

    /** Refus d'un sujet par le responsable de filière (US-16) : le motif est obligatoire. */
    public record DemandeRefus(@NotBlank @Size(max = 1000) String motif) {
    }

    public record FiliereCourte(Long id, String code, String nom) {
        static FiliereCourte de(Filiere f) {
            return new FiliereCourte(f.getId(), f.getCode(), f.getNom());
        }
    }

    /** Ligne de la liste « Mes sujets » ; {@code reprisDe} : année du projet repris, sinon null (US-80). */
    public record SujetResume(Long id, String titre, String domaine, int nbEtudiants, StatutSujet statut,
            String annee, List<FiliereCourte> filieres, Instant dateModification, String reprisDe) {
        static SujetResume de(Sujet s, String reprisDe) {
            return new SujetResume(s.getId(), s.getTitre(), s.getDomaine(), s.getNbEtudiants(), s.getStatut(),
                    s.getAnnee().getLibelle(), filieresDe(s), s.getDateModification(), reprisDe);
        }
    }

    /** Ligne de la liste « Sujets à valider » du responsable de filière (US-16). */
    public record SujetAValider(Long id, String titre, String domaine, int nbEtudiants,
            List<FiliereCourte> filieres, PersonneCourte auteur, String entreprise, Instant dateSoumission,
            boolean dejaRefuse) {
        static SujetAValider de(Sujet s) {
            return new SujetAValider(s.getId(), s.getTitre(), s.getDomaine(), s.getNbEtudiants(), filieresDe(s),
                    PersonneCourte.de(s.getAuteur()), s.getEntreprise(), s.getDateSoumission(),
                    s.getMotifRefus() != null);
        }
    }

    public record PersonneCourte(Long id, String nom, String prenom) {
        static PersonneCourte de(Utilisateur u) {
            return u == null ? null : new PersonneCourte(u.getId(), u.getNom(), u.getPrenom());
        }
    }

    /** US-80 : ce sujet est la copie de celui d'un projet de cette année ; son premier auteur, s'il a changé. */
    public record Reprise(String annee, String auteurOrigine) {
        static Reprise de(Projet p) {
            Utilisateur premier = p.auteurOrigine();
            return new Reprise(p.getAnneeOrigine(),
                    premier == null ? null : premier.getPrenom() + " " + premier.getNom());
        }
    }

    /**
     * Fiche d'un sujet. Les drapeaux disent ce que la personne qui consulte peut faire :
     * modifier ou soumettre (son auteur), valider ou refuser (un responsable concerné). Hors de l'année
     * active, ils sont tous faux et {@code raisonVerrou} l'explique tant que le sujet n'est pas validé (US-54).
     */
    public record SujetVue(Long id, String titre, String description, String objectifs, String prerequis,
            String domaine, int nbEtudiants, List<String> technologies, List<FiliereCourte> filieres,
            StatutSujet statut, String motifRefus, String annee, PersonneCourte auteur, String entreprise,
            Instant dateCreation, Instant dateModification, Instant dateSoumission,
            PersonneCourte decideur, Instant dateDecision,
            boolean modifiable, boolean soumettable, boolean decidable, String raisonVerrou, Reprise reprise) {
        static SujetVue de(Sujet s, Droits d, Reprise reprise) {
            boolean modifiable = d.auteur() && s.isModifiable();
            boolean soumettable = d.auteur() && s.getStatut() == StatutSujet.BROUILLON;
            boolean decidable = d.responsable() && s.getStatut() == StatutSujet.SOUMIS;
            String verrou = s.getAnnee().raisonVerrou();
            boolean ouverte = verrou == null;
            boolean enCours = s.isModifiable() || s.getStatut() == StatutSujet.SOUMIS;
            return new SujetVue(s.getId(), s.getTitre(), s.getDescription(), s.getObjectifs(), s.getPrerequis(),
                    s.getDomaine(), s.getNbEtudiants(), s.getTechnologies(), filieresDe(s), s.getStatut(),
                    s.getMotifRefus(), s.getAnnee().getLibelle(), PersonneCourte.de(s.getAuteur()),
                    s.getEntreprise(), s.getDateCreation(), s.getDateModification(), s.getDateSoumission(),
                    PersonneCourte.de(s.getDecideur()), s.getDateDecision(),
                    ouverte && modifiable, ouverte && soumettable, ouverte && decidable,
                    enCours && (d.auteur() || d.responsable()) ? verrou : null, reprise);
        }
    }

    /** Filtres du catalogue (US-17) ; un champ vide ne filtre pas. */
    public record FiltresCatalogue(Long filiere, String domaine, String technologie, Long encadrant,
            String texte) {
    }

    /** Carte d'un sujet dans le catalogue (US-17). */
    public record SujetCatalogue(Long id, String titre, String apercu, String domaine, int nbEtudiants,
            List<FiliereCourte> filieres, List<String> technologies, PersonneCourte encadrant,
            String entreprise) {
        static final int LONGUEUR_APERCU = 280;

        static SujetCatalogue de(Sujet s) {
            return new SujetCatalogue(s.getId(), s.getTitre(), apercu(s.getDescription()), s.getDomaine(),
                    s.getNbEtudiants(), filieresDe(s), s.getTechnologies(), PersonneCourte.de(s.getAuteur()),
                    s.getEntreprise());
        }

        /** Début de la description, coupé à la fin d'un mot. */
        static String apercu(String texte) {
            if (texte.length() <= LONGUEUR_APERCU) {
                return texte;
            }
            int fin = texte.lastIndexOf(' ', LONGUEUR_APERCU);
            return texte.substring(0, fin > 0 ? fin : LONGUEUR_APERCU).strip() + " …";
        }
    }

    /** Valeurs proposées dans les listes de filtres : celles des sujets visibles, avant filtrage. */
    public record Facettes(List<FiliereCourte> filieres, List<String> domaines, List<String> technologies,
            List<PersonneCourte> encadrants) {
    }

    /**
     * Réponse du catalogue. {@code filiereImposee} est la filière de l'étudiant connecté (le filtre
     * par filière ne s'applique alors pas) ; {@code totalVisible} compte les sujets avant filtrage.
     * {@code binomesAutorises} dit si la filière de l'étudiant permet les binômes cette année (US-20) :
     * sinon, un sujet prévu pour deux étudiants y est réalisé seul. Null pour le personnel.
     */
    public record Catalogue(String annee, FiliereCourte filiereImposee, int totalVisible,
            List<SujetCatalogue> sujets, Facettes facettes, Boolean binomesAutorises) {
    }

    /** Lien entre la personne qui consulte et le sujet. */
    record Droits(boolean auteur, boolean responsable) {
    }

    static List<FiliereCourte> filieresDe(Sujet s) {
        return s.getFilieres().stream()
                .sorted(Comparator.comparing(Filiere::getCode))
                .map(FiliereCourte::de)
                .toList();
    }
}
