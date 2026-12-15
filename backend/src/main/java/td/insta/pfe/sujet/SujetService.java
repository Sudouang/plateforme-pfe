package td.insta.pfe.sujet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.sujet.SujetDtos.DemandeSujet;
import td.insta.pfe.sujet.SujetDtos.SujetResume;
import td.insta.pfe.sujet.SujetDtos.SujetVue;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Proposition des sujets par les enseignants (US-14, BF-01). Un sujet est rattaché à l'année
 * universitaire active et naît à l'état brouillon : seul son auteur le voit.
 */
@Service
@Transactional
public class SujetService {

    private final SujetRepository sujets;
    private final FiliereRepository filieres;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;

    public SujetService(SujetRepository sujets, FiliereRepository filieres, AnneeUniversitaireRepository annees,
            UtilisateurRepository utilisateurs) {
        this.sujets = sujets;
        this.filieres = filieres;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
    }

    public SujetVue proposer(DemandeSujet d, Long auteurId) {
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Aucune année universitaire n'est active : l'administrateur doit d'abord en ouvrir une."));
        Utilisateur auteur = utilisateurs.findById(auteurId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        Sujet sujet = sujets.save(new Sujet(auteur, annee, contenu(d)));
        return SujetVue.de(sujet);
    }

    /** Corrige un brouillon ou un sujet refusé (US-15, BF-02). */
    public SujetVue modifier(Long id, DemandeSujet d, Long auteurId) {
        Sujet sujet = modifiablePar(id, auteurId);
        sujet.modifier(contenu(d));
        return SujetVue.de(sujet);
    }

    /** Retire définitivement un brouillon ou un sujet refusé (US-15, BF-02). */
    public void retirer(Long id, Long auteurId) {
        sujets.delete(modifiablePar(id, auteurId));
    }

    private Sujet modifiablePar(Long id, Long auteurId) {
        Sujet sujet = sujets.findWithDetailsById(id)
                .filter(s -> s.getAuteur().getId().equals(auteurId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sujet introuvable."));
        if (!sujet.isModifiable()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, raisonVerrou(sujet.getStatut()));
        }
        return sujet;
    }

    private static String raisonVerrou(StatutSujet statut) {
        return statut == StatutSujet.SOUMIS
                ? "Ce sujet attend la décision du responsable de filière : "
                        + "il ne peut pas être modifié pour l'instant."
                : "Ce sujet a été validé : il ne peut plus être modifié ni retiré.";
    }

    @Transactional(readOnly = true)
    public List<SujetResume> mesSujets(Long auteurId) {
        return sujets.findByAuteurIdOrderByDateModificationDesc(auteurId).stream().map(SujetResume::de).toList();
    }

    /** Pour l'instant, seul l'auteur consulte son sujet ; les autres reçoivent 404 (rien n'est révélé). */
    @Transactional(readOnly = true)
    public SujetVue consulter(Long id, Long utilisateurId) {
        return sujets.findWithDetailsById(id)
                .filter(s -> s.getAuteur().getId().equals(utilisateurId))
                .map(SujetVue::de)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sujet introuvable."));
    }

    @Transactional(readOnly = true)
    public List<String> domaines() {
        return sujets.domaines();
    }

    private Sujet.Contenu contenu(DemandeSujet d) {
        String prerequis = d.prerequis() == null || d.prerequis().isBlank() ? null : d.prerequis().trim();
        return new Sujet.Contenu(d.titre().trim(), d.description().trim(), d.objectifs().trim(), prerequis,
                domaine(d.domaine()), d.nbEtudiants(), filieresVisees(d.filiereIds()),
                technologies(d.technologies()));
    }

    /** Réutilise l'écriture d'un domaine existant : « génie logiciel » rejoint « Génie logiciel ». */
    private String domaine(String saisi) {
        String propre = espaces(saisi);
        return sujets.domaines().stream().filter(propre::equalsIgnoreCase).findFirst().orElse(propre);
    }

    private List<Filiere> filieresVisees(Set<Long> ids) {
        List<Filiere> trouvees = filieres.findAllById(ids);
        if (trouvees.size() != ids.size()) {
            throw invalide("Une des filières choisies n'existe pas.");
        }
        trouvees.stream().filter(f -> !f.isActif()).findFirst().ifPresent(f -> {
            throw invalide("La filière " + f.getCode() + " n'est plus active.");
        });
        return trouvees;
    }

    /** Espaces nettoyés, doublons retirés sans tenir compte de la casse, ordre de saisie conservé. */
    static List<String> technologies(List<String> saisies) {
        List<String> resultat = new ArrayList<>();
        Set<String> vues = new HashSet<>();
        if (saisies != null) {
            for (String t : saisies) {
                String propre = espaces(t);
                if (!propre.isEmpty() && vues.add(propre.toLowerCase(Locale.ROOT))) {
                    resultat.add(propre);
                }
            }
        }
        return resultat;
    }

    /** Retire les espaces en trop, sans expression régulière (règle Sonar java:S8786). */
    static String espaces(String texte) {
        StringBuilder sb = new StringBuilder(texte.length());
        boolean blanc = false;
        for (char c : texte.strip().toCharArray()) {
            if (Character.isWhitespace(c)) {
                blanc = true;
            } else {
                if (blanc) {
                    sb.append(' ');
                }
                sb.append(c);
                blanc = false;
            }
        }
        return sb.toString();
    }

    private static ResponseStatusException invalide(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
