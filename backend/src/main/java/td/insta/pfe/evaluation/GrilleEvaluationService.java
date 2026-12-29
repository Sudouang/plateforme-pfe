package td.insta.pfe.evaluation;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.CritereVue;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.DemandeCritere;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.DemandeGrille;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.GrilleFiliere;
import td.insta.pfe.evaluation.GrilleEvaluationDtos.Grilles;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Grille d'évaluation de chaque filière pour l'année active (US-49), gérée par le responsable de la
 * filière ou l'administrateur. L'INSTA n'a pas encore fourni de grille officielle (H-31) : une filière
 * sans grille reste sans grille, aucune n'est proposée. Dès la première note du jury, la grille ne se
 * modifie plus (US-50).
 */
@Service
@Transactional
public class GrilleEvaluationService {

    static final int TOTAL = 100;

    private static final BigDecimal PONDERATION_MIN = BigDecimal.ONE;
    private static final BigDecimal PONDERATION_MAX = BigDecimal.valueOf(TOTAL);

    private final GrilleEvaluationRepository grilles;
    private final NoteRepository notes;
    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;

    public GrilleEvaluationService(GrilleEvaluationRepository grilles, NoteRepository notes,
            PerimetreFilieres perimetre, AnneeUniversitaireRepository annees, UtilisateurRepository utilisateurs) {
        this.grilles = grilles;
        this.notes = notes;
        this.perimetre = perimetre;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
    }

    @Transactional(readOnly = true)
    public Grilles grilles(Long utilisateurId) {
        AnneeUniversitaire annee = anneeActive();
        List<Filiere> filieres = perimetre.de(utilisateurId);
        Map<Long, GrilleEvaluation> parFiliere = grilles
                .findByAnneeIdAndFiliereIdIn(annee.getId(), filieres.stream().map(Filiere::getId).toList()).stream()
                .collect(Collectors.toMap(g -> g.getFiliere().getId(), Function.identity()));
        Set<Long> notees = notes.grillesNotees(parFiliere.values().stream().map(GrilleEvaluation::getId).toList());
        return new Grilles(annee.getLibelle(),
                filieres.stream().map(f -> vue(f, parFiliere.get(f.getId()), notees)).toList());
    }

    @Transactional(readOnly = true)
    public GrilleFiliere lire(Long utilisateurId, Long filiereId) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        GrilleEvaluation grille = grille(filiere, anneeActive());
        return vue(filiere, grille, grille == null ? Set.of() : notes.grillesNotees(Set.of(grille.getId())));
    }

    public GrilleFiliere enregistrer(Long utilisateurId, Long filiereId, DemandeGrille demande) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        AnneeUniversitaire annee = anneeActive();
        List<LigneGrille> lignes = verifier(demande.criteres());
        Utilisateur auteur = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));

        GrilleEvaluation grille = grille(filiere, annee);
        if (!Objects.equals(demande.version(), grille == null ? null : grille.getVersion())) {
            throw conflit(filiere);
        }
        if (grille == null) {
            return vue(filiere, creer(filiere, annee, auteur, lignes), Set.of());
        }
        if (!grille.reconnait(lignes)) {
            throw refus("Un des critères envoyés ne fait pas partie de cette grille : rechargez la page.");
        }
        modifier(filiere, grille, auteur, lignes);
        return vue(filiere, grille, Set.of());
    }

    /** Deux premiers enregistrements simultanés : le second se heurte à l'unicité (filière, année). */
    private GrilleEvaluation creer(Filiere filiere, AnneeUniversitaire annee, Utilisateur auteur,
            List<LigneGrille> lignes) {
        try {
            return grilles.saveAndFlush(new GrilleEvaluation(filiere, annee, auteur, lignes));
        } catch (DataIntegrityViolationException _) {
            throw conflit(filiere);
        }
    }

    /**
     * Trois écritures successives. La grille d'abord : sa version révèle une modification simultanée
     * avant de toucher aux critères, et sa ligne reste verrouillée jusqu'à la fin de la transaction.
     * Puis les retraits et les libellés libérés, enfin les nouvelles valeurs : Hibernate écrirait
     * sinon les ajouts avant les suppressions, et un libellé repris violerait l'unicité.
     */
    private void modifier(Filiere filiere, GrilleEvaluation grille, Utilisateur auteur, List<LigneGrille> lignes) {
        try {
            grille.signer(auteur);
            grilles.flush();
        } catch (ObjectOptimisticLockingFailureException _) {
            throw conflit(filiere);
        }
        // Après le verrou : une note en cours d'enregistrement est validée, donc visible ici.
        if (!notes.grillesNotees(Set.of(grille.getId())).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Le jury a commencé à noter avec la grille de "
                    + filiere.getCode() + " : elle ne se modifie plus.");
        }
        grille.retirerAbsents(lignes);
        grilles.flush();
        grille.appliquer(lignes);
        grilles.flush();
    }

    /** Les lignes prêtes à enregistrer, ou le premier problème de la liste, en français. */
    private static List<LigneGrille> verifier(List<DemandeCritere> criteres) {
        if (criteres.isEmpty()) {
            throw refus("Ajoutez au moins un critère à la grille.");
        }
        List<LigneGrille> lignes = new ArrayList<>();
        Set<String> libelles = new HashSet<>();
        for (DemandeCritere c : criteres) {
            int numero = lignes.size() + 1;
            String libelle = Critere.propre(c.libelle());
            if (libelle.isEmpty()) {
                throw refus("Le critère n° " + numero + " n'a pas de libellé.");
            }
            if (libelle.length() > Critere.LONGUEUR_LIBELLE) {
                throw refus("Le libellé du critère n° " + numero + " dépasse " + Critere.LONGUEUR_LIBELLE
                        + " caractères.");
            }
            if (!libelles.add(Critere.normaliser(libelle))) {
                throw refus("Deux critères portent le libellé « " + libelle + " ».");
            }
            if (!estPonderation(c.ponderation())) {
                throw refus("La pondération du critère « " + libelle + " » doit être un nombre entier de 1 à "
                        + TOTAL + ".");
            }
            lignes.add(new LigneGrille(c.id(), libelle, c.ponderation().intValue()));
        }
        int total = lignes.stream().mapToInt(LigneGrille::ponderation).sum();
        if (total != TOTAL) {
            String ecart = total < TOTAL ? "il manque " + (TOTAL - total) + " %."
                    : "il y a " + (total - TOTAL) + " % de trop.";
            throw refus("Le total des pondérations est de " + total + " % au lieu de " + TOTAL + " % : " + ecart);
        }
        return lignes;
    }

    private static boolean estPonderation(BigDecimal p) {
        return p != null && p.compareTo(PONDERATION_MIN) >= 0 && p.compareTo(PONDERATION_MAX) <= 0
                && p.stripTrailingZeros().scale() <= 0;
    }

    private GrilleEvaluation grille(Filiere filiere, AnneeUniversitaire annee) {
        return grilles.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId()).orElse(null);
    }

    private static GrilleFiliere vue(Filiere f, GrilleEvaluation g, Set<Long> notees) {
        if (g == null) {
            return new GrilleFiliere(f.getId(), f.getCode(), f.getNom(), null, List.of(), null, null, false);
        }
        return new GrilleFiliere(f.getId(), f.getCode(), f.getNom(), g.getVersion(),
                g.getCriteres().stream().map(c -> new CritereVue(c.getId(), c.getLibelle(), c.getPonderation()))
                        .toList(),
                g.getAuteur().getPrenom() + " " + g.getAuteur().getNom(), g.getDateModification(),
                notees.contains(g.getId()));
    }

    private AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                "Aucune année universitaire n'est active."));
    }

    private static ResponseStatusException refus(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    /** Sans la cause : GestionnaireErreurs la reconnaîtrait et répondrait son message général. */
    private static ResponseStatusException conflit(Filiere filiere) {
        return new ResponseStatusException(HttpStatus.CONFLICT, "La grille de " + filiere.getCode()
                + " vient d'être enregistrée par quelqu'un d'autre : rechargez-la, puis refaites vos changements.");
    }
}
