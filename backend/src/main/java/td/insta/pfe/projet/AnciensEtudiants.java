package td.insta.pfe.projet;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.compte.ProfilEtudiant;

/**
 * US-80 : les étudiants d'une filière qui ont eu un projet une année passée. La plateforme ne sait pas qui
 * est inscrit une année donnée ; la règle se déduit donc des projets :
 * <ul>
 * <li>le dernier projet a des résultats publiés : l'étudiant a soutenu, il sort des listes de l'année ;</li>
 * <li>sinon, ce projet attend d'être repris ;</li>
 * <li>un étudiant qui a un groupe cette année n'est jamais retiré : le réinscrire crée son groupe.</li>
 * </ul>
 * La règle vaut par filière : un diplômé de licence peut revenir en master. Elle ne regarde pas la note,
 * car aucun seuil de réussite n'est connu.
 */
@Component
public class AnciensEtudiants {

    private final ProjetRepository projets;
    private final GroupeRepository groupes;

    AnciensEtudiants(ProjetRepository projets, GroupeRepository groupes) {
        this.projets = projets;
        this.groupes = groupes;
    }

    /** Le dernier projet passé d'un étudiant dans sa filière ; {@code enGroupe} : il a un groupe cette année. */
    public record Ancien(Long etudiantId, Long filiereId, String annee, String titre, boolean soutenu,
            boolean enGroupe) {

        public boolean estRetire() {
            return soutenu && !enGroupe;
        }

        /** Son projet attend d'être repris, et il n'a encore rien choisi d'autre cette année. */
        public boolean attendUneReprise() {
            return !soutenu && !enGroupe;
        }
    }

    public List<Ancien> de(Collection<Long> filieres, AnneeUniversitaire active) {
        if (filieres.isEmpty()) {
            return List.of();
        }
        Set<Long> enGroupe = new HashSet<>(groupes.etudiantsEnGroupe(active.getId()));
        Map<Long, Ancien> derniers = new LinkedHashMap<>();
        // Les plus récents d'abord : le premier projet lu pour un étudiant est le dernier qu'il a eu.
        for (Object[] l : projets.passesDesEtudiants(filieres, active.getDateDebut())) {
            Long etudiant = (Long) l[0];
            derniers.putIfAbsent(etudiant, new Ancien(etudiant, (Long) l[1], (String) l[2], (String) l[3],
                    (Long) l[4] > 0, enGroupe.contains(etudiant)));
        }
        return List.copyOf(derniers.values());
    }

    /** Ceux qui ont soutenu et ne sont pas réinscrits : hors des listes de l'année de cette filière. */
    public Set<Long> retires(Long filiereId, AnneeUniversitaire active) {
        return de(List.of(filiereId), active).stream().filter(Ancien::estRetire).map(Ancien::etudiantId)
                .collect(Collectors.toSet());
    }

    /** Le même message partout où l'étudiant essaie d'agir. */
    public static String explication(String annee) {
        return "Vous avez déjà soutenu votre projet, en " + annee + ". Pour refaire un PFE cette année, demandez au "
                + "responsable de votre filière de vous réinscrire.";
    }

    /** L'année où cet étudiant a soutenu, s'il est hors des listes de cette année ; sinon vide. */
    public Optional<String> retireDepuis(ProfilEtudiant profil, AnneeUniversitaire active) {
        if (groupes.deLEtudiant(profil.getId(), active.getId()).isPresent()) {
            return Optional.empty();
        }
        return projets.passesDe(profil.getId(), profil.getFiliere().getId(), active.getDateDebut()).stream()
                .findFirst().filter(p -> projets.resultatsPublies(p.getId()))
                .map(p -> p.getGroupe().getAnnee().getLibelle());
    }
}
