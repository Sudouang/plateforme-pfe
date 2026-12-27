package td.insta.pfe.soutenance;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import td.insta.pfe.soutenance.ProblemePlanning.Personne;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Peut-on mettre une soutenance à une autre place, jury conservé (US-44, H-23), ou faire entrer une
 * personne dans son jury (US-76, H-24) ? Les règles sont
 * celles des contraintes dures C-03 à C-05 et de la liste des jurés autorisés, appliquées avec les
 * données du moment : disponibilités, jurés autorisés actifs, salles actives et soutenances des
 * autres filières. Le même contrôle sert à l'état des cases de la grille et au déplacement lui-même :
 * le navigateur n'en a aucune copie.
 *
 * <p>Une autre filière n'est nommée que si elle fait partie du périmètre de l'appelant, comme pour
 * le calcul en cours (US-42).
 */
final class ControleAjustement {

    private final ProblemePlanning probleme;
    private final Planning planning;
    private final List<Soutenance> autresFilieres;
    private final Set<Long> perimetre;
    private final Set<Long> jures;
    private final Set<Long> sallesActives;

    /**
     * @param probleme le planning lu avec les données du moment (disponibilités, jurés autorisés)
     * @param autresFilieres soutenances des autres filières de l'année
     * @param perimetre filières sur lesquelles l'appelant peut agir
     * @param sallesActives salles actives en ce moment
     */
    ControleAjustement(ProblemePlanning probleme, Planning planning, List<Soutenance> autresFilieres,
            Set<Long> perimetre, Set<Long> sallesActives) {
        this.probleme = probleme;
        this.planning = planning;
        this.autresFilieres = autresFilieres;
        this.perimetre = perimetre;
        this.jures = probleme.jures().stream().map(Personne::id).collect(Collectors.toSet());
        this.sallesActives = sallesActives;
    }

    /** Ce qui empêche le jury de la soutenance de siéger à ce créneau ; {@code null} si rien. */
    String raisonJury(Soutenance soutenance, Creneau creneau) {
        Plage plage = creneau.plage();
        for (MembreJury membre : membres(soutenance)) {
            Utilisateur u = membre.getUtilisateur();
            String qui = PlanningDtos.nom(u) + " (" + libelle(membre.getRole()) + ")";
            String raison = raisonPersonne(soutenance, u, membre.getRole(), plage, qui);
            if (raison != null) {
                return raison;
            }
        }
        return null;
    }

    /**
     * Ce qui empêche cette personne d'entrer dans le jury de la soutenance, avec ce rôle, à sa place
     * actuelle (US-76) ; {@code null} si rien. Seule la personne qui entre est contrôlée : un
     * problème déjà présent chez un autre membre ne la concerne pas.
     */
    String raisonEntrant(Soutenance soutenance, Utilisateur u, RoleJury role) {
        return raisonPersonne(soutenance, u, role, soutenance.getCreneau().plage(), PlanningDtos.nom(u));
    }

    /**
     * Ce qui empêche cette personne de prendre ce rôle à cette heure dans le jury d'une soutenance
     * encore non placée (US-77) ; {@code null} si rien.
     */
    String raisonEntrant(Utilisateur u, RoleJury role, Plage plage) {
        return raisonPersonne(null, u, role, plage, PlanningDtos.nom(u));
    }

    /** Ce qui empêche l'encadrant interne d'un projet non placé de siéger à cette heure (US-77). */
    String raisonEncadrant(Utilisateur encadrant, Plage plage) {
        return raisonPersonne(null, encadrant, RoleJury.ENCADRANT, plage,
                PlanningDtos.nom(encadrant) + " (encadrant)");
    }

    /** @param soutenance la soutenance concernée, ignorée dans le planning ; {@code null} si elle n'est pas placée */
    private String raisonPersonne(Soutenance soutenance, Utilisateur u, RoleJury role, Plage plage, String qui) {
        if (role != RoleJury.ENCADRANT && !jures.contains(u.getId())) {
            return qui + " n'est plus dans les jurés autorisés de " + planning.getFiliere().getCode() + ".";
        }
        if (!probleme.disponible(u.getId(), plage)) {
            return qui + " n'est pas disponible à cette heure.";
        }
        for (Soutenance autre : planning.getSoutenances()) {
            if (autre != soutenance && chevauche(autre, plage) && siege(autre, u)) {
                return qui + " siège déjà à cette heure dans la soutenance « " + titre(autre) + " ».";
            }
        }
        for (Soutenance autre : autresFilieres) {
            if (chevauche(autre, plage) && siege(autre, u)) {
                return qui + " siège déjà " + filiere(autre, "dans une autre filière") + " à cette heure.";
            }
        }
        return null;
    }

    /**
     * Ce qui empêche ce membre de siéger dans le jury de sa soutenance, à sa place actuelle, avec les
     * données du moment (US-45) ; {@code null} si rien.
     */
    String raisonMembre(Soutenance soutenance, MembreJury membre) {
        Utilisateur u = membre.getUtilisateur();
        return raisonPersonne(soutenance, u, membre.getRole(), soutenance.getCreneau().plage(),
                PlanningDtos.nom(u) + " (" + libelle(membre.getRole()) + ")");
    }

    /**
     * Ce qui empêche la soutenance de garder sa salle, avec les données du moment (US-45) ;
     * {@code null} si rien. Le texte ne dit pas quoi faire : la publication le dit à part.
     */
    String raisonSallePubliee(Soutenance soutenance) {
        Salle salle = soutenance.getSalle();
        if (!sallesActives.contains(salle.getId())) {
            return salle.getNom() + " a été désactivée.";
        }
        Plage plage = soutenance.getCreneau().plage();
        Soutenance occupant = occupant(planning.getSoutenances(), soutenance, plage, salle);
        if (occupant != null) {
            return salle.getNom() + " accueille aussi la soutenance « " + titre(occupant) + " » à cette heure.";
        }
        Soutenance ailleurs = occupant(autresFilieres, soutenance, plage, salle);
        return ailleurs == null ? null
                : salle.getNom() + " est prise " + filiere(ailleurs, "par une autre filière") + " à cette heure.";
    }

    boolean salleActive(Salle salle) {
        return sallesActives.contains(salle.getId());
    }

    /** La personne fait-elle partie de la liste des jurés autorisés actifs de la filière ? */
    boolean autorise(Utilisateur u) {
        return jures.contains(u.getId());
    }

    /**
     * Ce qui empêche d'utiliser cette salle à ce créneau ; {@code null} si rien.
     *
     * @param soutenance la soutenance à mettre dans la salle ; {@code null} si elle n'est pas placée
     */
    String raisonSalle(Soutenance soutenance, Creneau creneau, Salle salle) {
        if (!sallesActives.contains(salle.getId())) {
            return "Cette salle n'est plus active.";
        }
        Plage plage = creneau.plage();
        Soutenance occupant = occupant(planning.getSoutenances(), soutenance, plage, salle);
        if (occupant != null) {
            return "Salle occupée par la soutenance « " + titre(occupant) + " » : déplacez-la d'abord.";
        }
        Soutenance ailleurs = occupant(autresFilieres, soutenance, plage, salle);
        return ailleurs == null ? null : "Salle prise " + filiere(ailleurs, "par une autre filière") + " à cette heure.";
    }

    /** La soutenance de la liste, autre que celle donnée, qui occupe cette salle à cette heure ; {@code null} sinon. */
    private static Soutenance occupant(List<Soutenance> liste, Soutenance soutenance, Plage plage, Salle salle) {
        return liste.stream().filter(autre -> autre != soutenance && chevauche(autre, plage)
                && autre.getSalle().getId().equals(salle.getId())).findFirst().orElse(null);
    }

    /** La raison du refus, jury d'abord ; {@code null} si la place est possible. */
    String raison(Soutenance soutenance, Creneau creneau, Salle salle) {
        String jury = raisonJury(soutenance, creneau);
        return jury != null ? jury : raisonSalle(soutenance, creneau, salle);
    }

    private String filiere(Soutenance autre, String sinon) {
        var f = autre.getPlanning().getFiliere();
        if (!perimetre.contains(f.getId())) {
            return sinon;
        }
        return sinon.startsWith("par") ? "par " + f.getCode() : "en " + f.getCode();
    }

    private static List<MembreJury> membres(Soutenance soutenance) {
        return soutenance.getMembres().stream().sorted(Comparator.comparing(MembreJury::getRole)).toList();
    }

    private static boolean chevauche(Soutenance autre, Plage plage) {
        return autre.getCreneau().plage().chevauche(plage);
    }

    private static boolean siege(Soutenance autre, Utilisateur u) {
        return autre.getMembres().stream().anyMatch(m -> m.getUtilisateur().getId().equals(u.getId()));
    }

    private static String titre(Soutenance s) {
        return s.getProjet().getSujet().getTitre();
    }

    static String libelle(RoleJury role) {
        return switch (role) {
            case PRESIDENT -> "président";
            case RAPPORTEUR -> "rapporteur";
            case ENCADRANT -> "encadrant";
            case EXAMINATEUR -> "examinateur";
        };
    }
}
