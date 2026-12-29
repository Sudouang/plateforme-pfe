package td.insta.pfe.soutenance;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;
import java.util.Set;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.utilisateur.Utilisateur;

/** Un planning d'une seule soutenance, enregistré directement, pour les tests des autres paquets. */
public final class PlanningsEssai {

    private PlanningsEssai() {
    }

    /**
     * Enregistre un planning de la filière avec la soutenance de ce projet, son encadrant au jury,
     * et le publie si demandé (US-45).
     */
    public static void uneSoutenance(EntityManager em, Filiere filiere, AnneeUniversitaire annee, Projet projet,
            Utilisateur auteur, boolean publier) {
        avecJury(em, filiere, annee, projet, auteur, Map.of(RoleJury.ENCADRANT, projet.getEncadrant()), publier);
    }

    /** La même soutenance, à 8 h 00 le septième jour de l'année, avec ce jury ; rend son identifiant. */
    public static Long avecJury(EntityManager em, Filiere filiere, AnneeUniversitaire annee, Projet projet,
            Utilisateur auteur, Map<RoleJury, Utilisateur> jury, boolean publier) {
        LocalDate jour = annee.getDateDebut().plusDays(7);
        PeriodeSoutenance periode = new PeriodeSoutenance(filiere, annee, new Reglages(jour, jour,
                LocalTime.of(8, 0), LocalTime.of(9, 0), 60, Set.of(DayOfWeek.values()), null, null), auteur);
        em.persist(periode);
        Creneau creneau = new Creneau(periode, new Plage(jour, LocalTime.of(8, 0), LocalTime.of(9, 0)));
        em.persist(creneau);
        Salle salle = new Salle("Salle d'essai " + projet.getId(), 20, null);
        em.persist(salle);
        Planning planning = new Planning(filiere, annee, Algorithme.GLOUTON, 0, auteur);
        Soutenance soutenance = new Soutenance(planning, projet, creneau, salle);
        jury.forEach((role, personne) -> soutenance.ajouterMembre(personne, role));
        planning.ajouter(soutenance);
        if (publier) {
            planning.publier(auteur);
        }
        em.persist(planning);
        em.flush();
        return soutenance.getId();
    }

    /** Une soutenance de plus dans le planning publié de celle-ci, au même créneau, dans une autre salle. */
    public static Long ajouter(EntityManager em, Long soutenanceId, Projet projet, Map<RoleJury, Utilisateur> jury) {
        Soutenance voisine = em.find(Soutenance.class, soutenanceId);
        Salle salle = new Salle("Salle d'essai " + projet.getId(), 20, null);
        em.persist(salle);
        Soutenance s = new Soutenance(voisine.getPlanning(), projet, voisine.getCreneau(), salle);
        jury.forEach((role, personne) -> s.ajouterMembre(personne, role));
        s.planifier();
        em.persist(s);
        em.flush();
        return s.getId();
    }
}
