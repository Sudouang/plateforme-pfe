package td.insta.pfe.soutenance;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import td.insta.pfe.binome.MembreGroupe;
import td.insta.pfe.projet.EtatProjet;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Qui reçoit quoi pour un planning publié (US-78, H-27) : une seule entrée par personne, qui liste
 * toutes ses soutenances. Les membres du jury, les étudiants et l'encadrant externe invité (H-17) des
 * soutenances placées ; les étudiants des soutenances non placées reçoivent un avis.
 */
final class DestinatairesConvocations {

    /** Ce que la personne fait à cette soutenance. */
    enum Place {
        PRESIDENT("président"), RAPPORTEUR("rapporteur"), ENCADRANT("encadrant"), EXAMINATEUR("examinateur"),
        INVITE("invité(e), encadrant du projet"), ETUDIANT(null), NON_PLACEE(null);

        final String libelle;

        Place(String libelle) {
            this.libelle = libelle;
        }

        static Place de(RoleJury role) {
            return valueOf(role.name());
        }

        boolean jury() {
            return ordinal() <= EXAMINATEUR.ordinal();
        }
    }

    /**
     * Une soutenance, vue par une personne. Pour une soutenance non placée, seuls le projet et les
     * étudiants sont remplis.
     *
     * @param soutenanceId null pour une soutenance non placée
     * @param jury membres du jury dans l'ordre des rôles
     */
    record Ligne(Place place, Long soutenanceId, LocalDate date, LocalTime debut, LocalTime fin, String salle, String projet,
            List<String> etudiants, List<Membre> jury) {
    }

    /** Un membre du jury : son rôle en minuscules (« président ») et son nom. */
    record Membre(String role, String nom) {

        /** Par exemple « président Achta Adoum », comme dans la convocation. */
        String texte() {
            return role + " " + nom;
        }
    }

    record Destinataire(Utilisateur personne, TypeConvocation type, List<Ligne> lignes) {
    }

    private DestinatairesConvocations() {
    }

    /**
     * Les soutenances d'une seule personne dans ce planning (US-48) : les mêmes lignes que sa
     * convocation, pour que la page et l'e-mail disent toujours la même chose. Vide si elle n'y est pas.
     */
    static List<Ligne> lignesDe(Planning planning, Long personneId) {
        return de(planning).stream().filter(d -> d.personne().getId().equals(personneId))
                .findFirst().map(Destinataire::lignes).orElse(List.of());
    }

    static List<Destinataire> de(Planning planning) {
        Map<Long, Utilisateur> personnes = new LinkedHashMap<>();
        Map<Long, List<Ligne>> lignes = new LinkedHashMap<>();
        List<Soutenance> ordre = planning.getSoutenances().stream()
                .sorted(Comparator.comparing((Soutenance s) -> s.getCreneau().getDate())
                        .thenComparing(s -> s.getCreneau().getHeureDebut())
                        .thenComparing(s -> s.getSalle().getNom()))
                .toList();
        for (Soutenance s : ordre) {
            Projet projet = s.getProjet();
            List<String> etudiants = etudiants(projet);
            List<MembreJury> membres = membres(s);
            List<Membre> jury = jury(s);
            for (MembreJury m : membres) {
                ajouter(personnes, lignes, m.getUtilisateur(), ligne(Place.de(m.getRole()), s, etudiants, jury));
            }
            Utilisateur encadrant = projet.getEncadrant();
            if (encadrant.getRole() == Role.ENCADRANT_EXTERNE) {
                ajouter(personnes, lignes, encadrant, ligne(Place.INVITE, s, etudiants, jury));
            }
            for (MembreGroupe e : projet.getGroupe().getMembres()) {
                ajouter(personnes, lignes, e.getEtudiant(), ligne(Place.ETUDIANT, s, etudiants, jury));
            }
        }
        for (SoutenanceNonPlacee n : planning.getNonPlacees()) {
            Projet projet = n.getProjet();
            if (projet.getEtat() == EtatProjet.ABANDONNE) {
                continue;
            }
            Ligne ligne = new Ligne(Place.NON_PLACEE, null, null, null, null, null, projet.getSujet().getTitre(),
                    etudiants(projet), List.of());
            for (MembreGroupe e : projet.getGroupe().getMembres()) {
                ajouter(personnes, lignes, e.getEtudiant(), ligne);
            }
        }
        List<Destinataire> resultat = new ArrayList<>();
        personnes.forEach((id, p) -> resultat.add(new Destinataire(p, type(lignes.get(id)), lignes.get(id))));
        return resultat;
    }

    private static TypeConvocation type(List<Ligne> lignes) {
        if (lignes.stream().anyMatch(l -> l.place().jury())) {
            return TypeConvocation.JURE;
        }
        if (lignes.stream().anyMatch(l -> l.place() == Place.INVITE)) {
            return TypeConvocation.EXTERNE;
        }
        if (lignes.stream().anyMatch(l -> l.place() == Place.ETUDIANT)) {
            return TypeConvocation.ETUDIANT;
        }
        return TypeConvocation.AVIS;
    }

    private static Ligne ligne(Place place, Soutenance s, List<String> etudiants, List<Membre> jury) {
        Creneau c = s.getCreneau();
        return new Ligne(place, s.getId(), c.getDate(), c.getHeureDebut(), c.getHeureFin(),
                s.getSalle().getNom(), s.getProjet().getSujet().getTitre(), etudiants, jury);
    }

    /** Les membres du jury dans l'ordre des rôles : président, rapporteur, encadrant, examinateur. */
    private static List<MembreJury> membres(Soutenance s) {
        return s.getMembres().stream().sorted(Comparator.comparing(MembreJury::getRole)).toList();
    }

    /** Le jury tel que la convocation l'écrit ; repris par le PDF affiché (US-46). */
    static List<Membre> jury(Soutenance s) {
        return membres(s).stream()
                .map(m -> new Membre(Place.de(m.getRole()).libelle, PlanningDtos.nom(m.getUtilisateur()))).toList();
    }

    static List<String> etudiants(Projet projet) {
        return projet.getGroupe().getMembres().stream().map(e -> PlanningDtos.nom(e.getEtudiant())).toList();
    }

    private static void ajouter(Map<Long, Utilisateur> personnes, Map<Long, List<Ligne>> lignes, Utilisateur u,
            Ligne ligne) {
        personnes.putIfAbsent(u.getId(), u);
        lignes.computeIfAbsent(u.getId(), k -> new ArrayList<>()).add(ligne);
    }
}
