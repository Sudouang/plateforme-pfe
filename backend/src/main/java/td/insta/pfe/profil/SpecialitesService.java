package td.insta.pfe.profil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.commun.Textes;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Spécialités des enseignants et des responsables de filière (US-74). Chacun saisit les siennes
 * dans « Mon profil », avec des suggestions tirées des domaines des sujets ; l'administrateur ne
 * les saisit pas (H-19, à confirmer auprès de l'INSTA). Deux spécialités qui ne diffèrent que par
 * les majuscules, les accents ou les espaces sont la même : c'est aussi ainsi que le planning
 * (US-42) les comparera au domaine d'un sujet.
 */
@Service
public class SpecialitesService {

    /** Garde-fou contre une saisie démesurée, pas une règle de l'INSTA. */
    public static final int NOMBRE_MAX = 10;
    public static final int LONGUEUR_MAX = 100;

    private static final Set<Role> ROLES = Set.of(Role.ENSEIGNANT, Role.RESPONSABLE);
    private static final Comparator<String> ORDRE = Comparator.comparing(Textes::normaliser);

    private final SpecialiteRepository specialites;
    private final SujetRepository sujets;

    public SpecialitesService(SpecialiteRepository specialites, SujetRepository sujets) {
        this.specialites = specialites;
        this.sujets = sujets;
    }

    /** Seuls les enseignants et les responsables ont des spécialités. */
    public static boolean concerne(Utilisateur u) {
        return ROLES.contains(u.getRole());
    }

    @Transactional(readOnly = true)
    public List<String> de(Utilisateur u) {
        return specialites.findByUtilisateurId(u.getId()).stream().map(Specialite::getLibelle).sorted(ORDRE).toList();
    }

    /** Remplace toute la liste de l'utilisateur ; renvoie la liste enregistrée, triée. */
    @Transactional
    public List<String> remplacer(Utilisateur u, List<String> saisies) {
        if (!concerne(u)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Seuls les enseignants et les responsables de filière saisissent des spécialités.");
        }
        List<String> propres = nettoyer(saisies);
        specialites.supprimerDe(u.getId());
        specialites.saveAll(propres.stream().map(l -> new Specialite(u, l)).toList());
        return propres.stream().sorted(ORDRE).toList();
    }

    /** Domaines des sujets déjà saisis, une seule fois chacun aux majuscules et accents près. */
    @Transactional(readOnly = true)
    public List<String> suggestions() {
        Map<String, String> parCle = new LinkedHashMap<>();
        for (String domaine : sujets.domaines()) {
            if (domaine != null && !domaine.isBlank()) {
                parCle.putIfAbsent(Textes.normaliser(domaine), Textes.espaces(domaine));
            }
        }
        return parCle.values().stream().sorted(ORDRE).toList();
    }

    private static List<String> nettoyer(List<String> saisies) {
        Map<String, String> parCle = new LinkedHashMap<>();
        for (String saisie : saisies) {
            String propre = saisie == null ? "" : Textes.espaces(saisie);
            if (propre.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Une spécialité ne peut pas être vide.");
            }
            if (propre.length() > LONGUEUR_MAX) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Une spécialité compte " + LONGUEUR_MAX + " caractères au plus.");
            }
            if (parCle.putIfAbsent(Textes.normaliser(propre), propre) != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La spécialité « " + propre + " » est saisie deux fois.");
            }
        }
        if (parCle.size() > NOMBRE_MAX) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Vous pouvez saisir " + NOMBRE_MAX + " spécialités au plus.");
        }
        return new ArrayList<>(parCle.values());
    }
}
