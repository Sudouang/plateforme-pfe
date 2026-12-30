package td.insta.pfe.sujet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.annee.GardeAnnee;
import td.insta.pfe.commun.Textes;
import td.insta.pfe.compte.ProfilExterne;
import td.insta.pfe.compte.ProfilExterneRepository;
import td.insta.pfe.journal.ActionJournal;
import td.insta.pfe.journal.Journal;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.sujet.SujetDtos.DemandeSujet;
import td.insta.pfe.sujet.SujetDtos.Droits;
import td.insta.pfe.sujet.SujetDtos.Reprise;
import td.insta.pfe.sujet.SujetDtos.SujetAValider;
import td.insta.pfe.sujet.SujetDtos.SujetResume;
import td.insta.pfe.sujet.SujetDtos.SujetVue;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Cycle de vie d'un sujet. Proposé par un enseignant (US-14), il est rattaché à l'année active et
 * naît à l'état brouillon : seul son auteur le voit et le corrige (US-15). Une fois soumis, le
 * responsable d'une des filières visées le valide ou le refuse ; l'auteur est prévenu par e-mail
 * (US-16). Un seul responsable suffit, et il peut décider de ses propres sujets.
 */
@Service
@Transactional
public class SujetService {

    private static final Droits AUTEUR = new Droits(true, false);

    private final SujetRepository sujets;
    private final FiliereRepository filieres;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;
    private final ApplicationEventPublisher evenements;
    private final CatalogueService catalogue;
    private final ProfilExterneRepository profilsExternes;
    private final GardeAnnee garde;
    private final Journal journal;
    private final ProjetRepository projets;

    public SujetService(SujetRepository sujets, FiliereRepository filieres, AnneeUniversitaireRepository annees,
            UtilisateurRepository utilisateurs, ApplicationEventPublisher evenements, CatalogueService catalogue,
            ProfilExterneRepository profilsExternes, GardeAnnee garde, Journal journal,
            ProjetRepository projets) {
        this.sujets = sujets;
        this.filieres = filieres;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
        this.evenements = evenements;
        this.catalogue = catalogue;
        this.profilsExternes = profilsExternes;
        this.garde = garde;
        this.journal = journal;
        this.projets = projets;
    }

    /** Décision prise sur un sujet : l'e-mail à l'auteur part après la validation de la transaction. */
    public record SujetDecide(Long sujetId, String titre, String email, String prenom, boolean valide,
            String motif) {
    }

    public SujetVue proposer(DemandeSujet d, Long auteurId) {
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Aucune année universitaire n'est active : l'administrateur doit d'abord en ouvrir une."));
        Utilisateur auteur = utilisateurs.findById(auteurId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        String entreprise = entrepriseDe(auteur);
        Sujet sujet = new Sujet(auteur, annee, contenu(d));
        sujet.rattacherEntreprise(entreprise);
        return SujetVue.de(sujets.save(sujet), AUTEUR, null);
    }

    /**
     * Entreprise d'un encadrant externe, lue sur son profil (US-19) ; null pour un enseignant.
     * Sans profil, le sujet ne dirait pas d'où il vient : la proposition est refusée.
     */
    private String entrepriseDe(Utilisateur auteur) {
        if (auteur.getRole() != Role.ENCADRANT_EXTERNE) {
            return null;
        }
        return profilsExternes.findById(auteur.getId()).map(ProfilExterne::getEntreprise)
                .orElseThrow(() -> conflit("Votre compte n'indique pas votre entreprise : "
                        + "demandez à l'administrateur de la renseigner."));
    }

    /** Corrige un brouillon ou un sujet refusé (US-15, BF-02). */
    public SujetVue modifier(Long id, DemandeSujet d, Long auteurId) {
        Sujet sujet = modifiablePar(id, auteurId);
        sujet.rattacherEntreprise(entrepriseDe(sujet.getAuteur()));
        sujet.modifier(contenu(d));
        return vue(sujet, auteurId);
    }

    /** Retire définitivement un brouillon ou un sujet refusé (US-15, BF-02). */
    public void retirer(Long id, Long auteurId) {
        sujets.delete(modifiablePar(id, auteurId));
    }

    /**
     * Envoie un brouillon au responsable de filière (US-16). Il faut qu'au moins une des filières
     * visées ait un responsable en mesure de décider, sinon le sujet resterait bloqué.
     */
    public SujetVue soumettre(Long id, Long auteurId) {
        Sujet sujet = deLAuteur(id, auteurId);
        if (sujet.getStatut() != StatutSujet.BROUILLON) {
            throw conflit(switch (sujet.getStatut()) {
                case SOUMIS -> "Ce sujet est déjà soumis : il attend la décision du responsable.";
                case REFUSE -> "Corrigez d'abord ce sujet refusé : l'enregistrer le remet en brouillon.";
                default -> "Ce sujet a déjà été validé.";
            });
        }
        garde.exigerActive(sujet.getAnnee().getId());
        sujet.getFilieres().stream().filter(f -> !f.isActif()).findFirst().ifPresent(f -> {
            throw conflit("La filière " + f.getCode() + " n'est plus active : retirez-la du sujet avant de le soumettre.");
        });
        if (sujet.getFilieres().stream().noneMatch(f -> peutDecider(f.getResponsable()))) {
            throw conflit("Aucune des filières visées n'a de responsable pour valider ce sujet : "
                    + "contactez l'administrateur.");
        }
        sujet.soumettre();
        return vue(sujet, auteurId);
    }

    /** Sujets de l'année active qui attendent la décision de ce responsable (US-16). */
    @Transactional(readOnly = true)
    public List<SujetAValider> aValider(Long responsableId) {
        return sujets.aValider(responsableId).stream().map(SujetAValider::de).toList();
    }

    public SujetVue valider(Long id, Long responsableId) {
        Sujet sujet = aDecider(id, responsableId);
        sujet.valider(responsable(sujet, responsableId));
        annoncer(sujet);
        journaliser(ActionJournal.SUJET_VALIDE, sujet, responsableId);
        return vue(sujet, responsableId);
    }

    public SujetVue refuser(Long id, String motif, Long responsableId) {
        Sujet sujet = aDecider(id, responsableId);
        sujet.refuser(responsable(sujet, responsableId), motif.strip());
        annoncer(sujet);
        // Le motif reste sur le sujet : il n'entre jamais dans le journal.
        journaliser(ActionJournal.SUJET_REFUSE, sujet, responsableId);
        return vue(sujet, responsableId);
    }

    private void journaliser(ActionJournal action, Sujet sujet, Long responsableId) {
        sujets.flush();
        journal.noter(action, responsableId, sujet.getAnnee(),
                codesFilieres(sujet), sujet.getTitre(), null);
    }

    /** « GL, RT » : les filières visées, telles que le journal les garde. */
    static String codesFilieres(Sujet sujet) {
        return sujet.getFilieres().stream().map(Filiere::getCode).sorted().collect(Collectors.joining(", "));
    }

    /** Un sujet que ce responsable peut voir, et qui attend encore une décision. */
    private Sujet aDecider(Long id, Long responsableId) {
        Sujet sujet = sujets.findWithDetailsById(id)
                .filter(s -> droits(s, responsableId).responsable())
                .orElseThrow(SujetService::introuvable);
        if (sujet.getStatut() != StatutSujet.SOUMIS) {
            throw conflit("Ce sujet n'attend plus de décision : il a déjà été traité ou retiré de la validation.");
        }
        garde.exigerActive(sujet.getAnnee().getId());
        return sujet;
    }

    private static Utilisateur responsable(Sujet sujet, Long id) {
        return sujet.getFilieres().stream().map(Filiere::getResponsable)
                .filter(r -> r != null && r.getId().equals(id)).findFirst().orElseThrow();
    }

    private void annoncer(Sujet s) {
        Utilisateur a = s.getAuteur();
        evenements.publishEvent(new SujetDecide(s.getId(), s.getTitre(), a.getEmail(), a.getPrenom(),
                s.getStatut() == StatutSujet.VALIDE, s.getMotifRefus()));
    }

    private Sujet deLAuteur(Long id, Long auteurId) {
        return sujets.findWithDetailsById(id)
                .filter(s -> s.getAuteur().getId().equals(auteurId))
                .orElseThrow(SujetService::introuvable);
    }

    private Sujet modifiablePar(Long id, Long auteurId) {
        Sujet sujet = deLAuteur(id, auteurId);
        if (!sujet.isModifiable()) {
            throw conflit(raisonVerrou(sujet.getStatut()));
        }
        garde.exigerActive(sujet.getAnnee().getId());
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
        Map<Long, String> copies = new HashMap<>();
        projets.copiesDe(auteurId).forEach(c -> copies.put((Long) c[0], (String) c[1]));
        return sujets.findByAuteurIdOrderByDateModificationDesc(auteurId).stream()
                .map(s -> SujetResume.de(s, copies.get(s.getId()))).toList();
    }

    /**
     * L'auteur voit toujours son sujet ; le responsable d'une filière visée le voit dès qu'il est
     * soumis ; une fois validé, il est lisible depuis le catalogue (US-17). Les autres reçoivent
     * 404 : l'existence du sujet n'est pas révélée.
     */
    @Transactional(readOnly = true)
    public SujetVue consulter(Long id, Long utilisateurId) {
        return sujets.findWithDetailsById(id)
                .map(s -> {
                    Droits d = droits(s, utilisateurId);
                    boolean lisible = d.auteur() || d.responsable() || catalogue.lisibleAuCatalogue(s, utilisateurId);
                    return lisible ? SujetVue.de(s, d, projets.findBySujetIdAndReprisLeIsNotNull(id)
                            .map(Reprise::de).orElse(null)) : null;
                })
                .orElseThrow(SujetService::introuvable);
    }

    private static SujetVue vue(Sujet s, Long utilisateurId) {
        return SujetVue.de(s, droits(s, utilisateurId), null);
    }

    /** Le responsable ne voit pas les brouillons des autres : ils restent privés à leur auteur. */
    private static Droits droits(Sujet s, Long utilisateurId) {
        boolean auteur = s.getAuteur().getId().equals(utilisateurId);
        boolean responsable = (auteur || s.getStatut() != StatutSujet.BROUILLON)
                && s.getFilieres().stream().map(Filiere::getResponsable)
                        .anyMatch(r -> peutDecider(r) && r.getId().equals(utilisateurId));
        return new Droits(auteur, responsable);
    }

    /** Seul un compte actif au rôle de responsable décide pour sa filière. */
    private static boolean peutDecider(Utilisateur responsable) {
        return responsable != null && responsable.isActif() && responsable.getRole() == Role.RESPONSABLE;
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
    String domaine(String saisi) {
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

    /** Retire les espaces en trop (voir {@link Textes#espaces}). */
    static String espaces(String texte) {
        return Textes.espaces(texte);
    }

    private static ResponseStatusException introuvable() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Sujet introuvable.");
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException invalide(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
