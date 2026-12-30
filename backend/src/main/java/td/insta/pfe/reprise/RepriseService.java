package td.insta.pfe.reprise;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.affectation.AffectationService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.annee.GardeAnnee;
import td.insta.pfe.binome.BinomeService;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.MembreGroupe;
import td.insta.pfe.journal.ActionJournal;
import td.insta.pfe.journal.Journal;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.reprise.EvenementsReprise.AvisReprise;
import td.insta.pfe.reprise.RepriseDtos.AReprendre;
import td.insta.pfe.reprise.RepriseDtos.Confirmation;
import td.insta.pfe.reprise.RepriseDtos.DemandeReprise;
import td.insta.pfe.reprise.RepriseDtos.EncadrantPossible;
import td.insta.pfe.reprise.RepriseDtos.Membre;
import td.insta.pfe.reprise.RepriseDtos.Preparation;
import td.insta.pfe.reprise.RepriseDtos.Repris;
import td.insta.pfe.reprise.RepriseDtos.Reprises;
import td.insta.pfe.reunion.ReunionRepository;
import td.insta.pfe.soutenance.SoutenanceRepository;
import td.insta.pfe.soutenance.VerrouPublication;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Reprendre dans l'année active un projet qui n'a pas été soutenu (US-80). Le responsable de la filière,
 * ou l'administrateur, choisit les étudiants qui reviennent. Un nouveau groupe, une copie du sujet et un
 * nouveau projet, lié à l'ancien, sont créés dans l'année active, sans vœux ni affectation : l'année
 * passée n'est que lue, même archivée. Les règles sont dans {@link ExamenReprise}.
 *
 * <p>L'enregistrement prend les mêmes verrous, dans le même ordre, que l'ajustement d'une affectation :
 * celui de la publication d'un planning, puis celui de l'année. Il attend donc un lancement en cours.
 */
@Service
@Transactional
public class RepriseService {

    private final ExamenReprise examen;
    private final ProjetRepository projets;
    private final GroupeRepository groupes;
    private final SujetRepository sujets;
    private final SoutenanceRepository soutenances;
    private final ReunionRepository reunions;
    private final BinomeService binomes;
    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final GardeAnnee garde;
    private final UtilisateurRepository utilisateurs;
    private final VerrouPublication verrouPublication;
    private final ApplicationEventPublisher evenements;
    private final Journal journal;
    private final Clock horloge;

    RepriseService(ExamenReprise examen, ProjetRepository projets, GroupeRepository groupes, SujetRepository sujets,
            SoutenanceRepository soutenances, ReunionRepository reunions, BinomeService binomes,
            PerimetreFilieres perimetre, AnneeUniversitaireRepository annees, GardeAnnee garde,
            UtilisateurRepository utilisateurs, VerrouPublication verrouPublication,
            ApplicationEventPublisher evenements, Journal journal, Clock horloge) {
        this.examen = examen;
        this.projets = projets;
        this.groupes = groupes;
        this.sujets = sujets;
        this.soutenances = soutenances;
        this.reunions = reunions;
        this.binomes = binomes;
        this.perimetre = perimetre;
        this.annees = annees;
        this.garde = garde;
        this.utilisateurs = utilisateurs;
        this.verrouPublication = verrouPublication;
        this.evenements = evenements;
        this.journal = journal;
        this.horloge = horloge;
    }

    /** Les projets des filières de l'utilisateur qui peuvent se reprendre, et ceux repris cette année. */
    @Transactional(readOnly = true)
    public Reprises liste(Long utilisateurId) {
        AnneeUniversitaire active = anneeActive();
        List<Long> filieres = perimetre.de(utilisateurId).stream().map(Filiere::getId).toList();
        if (filieres.isEmpty()) {
            return new Reprises(active.getLibelle(), List.of(), List.of());
        }
        List<AReprendre> aReprendre = projets.nonSoutenusAvant(filieres, active.getDateDebut()).stream()
                .map(p -> aReprendre(p, active)).filter(Objects::nonNull).toList();
        return new Reprises(active.getLibelle(), aReprendre,
                projets.repris(filieres, active.getId()).stream().map(this::repris).toList());
    }

    /** Null quand plus personne n'attend ce projet : chacun l'a repris, ou en a un plus récent. */
    private AReprendre aReprendre(Projet p, AnneeUniversitaire active) {
        List<MembreGroupe> enAttente = p.getGroupe().getMembres().stream()
                .filter(m -> examen.attend(p, m.getEtudiant(), active)).toList();
        if (enAttente.isEmpty()) {
            return null;
        }
        String refus = examen.projet(p).refus();
        if (refus == null) {
            List<String> raisons = enAttente.stream().map(m -> examen.membre(p, m, active).refus()).toList();
            refus = raisons.contains(null) ? null : raisons.stream().distinct().collect(Collectors.joining(" "));
        }
        return new AReprendre(p.getId(), p.getGroupe().getFiliere().getCode(), p.getGroupe().getAnnee().getLibelle(),
                p.getSujet().getTitre(), nom(p.getEncadrant()), !ExamenReprise.peutEncadrer(p.getEncadrant()),
                enAttente.stream().map(m -> nom(m.getEtudiant())).toList(), refus);
    }

    private Repris repris(Projet p) {
        return new Repris(p.getId(), p.getGroupe().getFiliere().getCode(), p.getSujet().getTitre(),
                nom(p.getEncadrant()), auteurOrigine(p),
                p.getGroupe().getMembres().stream().map(m -> nom(m.getEtudiant())).toList(), p.getAnneeOrigine(),
                p.getReprisLe(), nom(p.getReprisPar()), nonAnnulable(p));
    }

    /** Ce projet, avec tout ce que le responsable doit savoir avant de le reprendre. */
    @Transactional(readOnly = true)
    public Preparation preparer(Long utilisateurId, Long projetId) {
        AnneeUniversitaire active = anneeActive();
        return preparer(projetPasse(utilisateurId, projetId, active), active);
    }

    private Preparation preparer(Projet p, AnneeUniversitaire active) {
        Groupe groupe = p.getGroupe();
        ExamenReprise.Etat etat = examen.projet(p);
        return new Preparation(p.getId(), groupe.getFiliere().getCode(), groupe.getAnnee().getLibelle(),
                active.getLibelle(), p.getSujet().getTitre(), nom(p.getEncadrant()),
                !ExamenReprise.peutEncadrer(p.getEncadrant()), auteurOrigine(p), etat.refus(),
                groupe.getMembres().stream().map(m -> examen.membre(p, m, active)).toList(),
                etat.confirmation() == null ? List.of() : List.of(etat.confirmation()),
                examen.encadrants(p, active), examen.effetSurPlanning(groupe.getFiliere(), active));
    }

    /** Reprend le projet pour les étudiants choisis, si tout ce qui doit l'être est confirmé. */
    public Reprises reprendre(Long utilisateurId, Long projetId, DemandeReprise demande) {
        AnneeUniversitaire active = verrouiller();
        Projet ancien = projetPasse(utilisateurId, projetId, active);
        Preparation etat = preparer(ancien, active);
        if (etat.refus() != null) {
            throw conflit(etat.refus());
        }
        List<Membre> choisis = etat.membres().stream().filter(m -> demande.etudiants().contains(m.id())).toList();
        if (choisis.size() != demande.etudiants().size()) {
            throw invalide("Un des étudiants choisis n'a pas réalisé ce projet.");
        }
        choisis.stream().map(Membre::refus).filter(Objects::nonNull).findFirst().ifPresent(refus -> {
            throw conflit(refus);
        });
        EncadrantPossible encadrant = encadrant(etat, demande.encadrantId());
        exigerConfirmations(etat, choisis, encadrant, demande.confirmations());

        Filiere filiere = ancien.getGroupe().getFiliere();
        List<Utilisateur> etudiants = ancien.getGroupe().getMembres().stream().map(MembreGroupe::getEtudiant)
                .filter(e -> demande.etudiants().contains(e.getId())).toList();
        binomes.quitterPourReprise(etudiants, active);
        Groupe groupe = groupes.save(Groupe.repris(active, filiere, etudiants));
        Sujet copie = sujets.save(Sujet.copiePourReprise(ancien.getSujet(),
                utilisateurs.getReferenceById(encadrant.id()), active, filiere, etudiants.size()));
        Projet projet = projets.saveAndFlush(Projet.reprendre(ancien, groupe, copie,
                utilisateurs.getReferenceById(utilisateurId), horloge.instant()));
        prevenir(projet, false);
        journal.noter(ActionJournal.PROJET_REPRIS, utilisateurId, active, filiere.getCode(), Journal.noms(groupe),
                "« " + copie.getTitre() + " », projet de " + projet.getAnneeOrigine() + "."
                        + (etat.encadrantParti() ? " Nouvel encadrant : " + encadrant.nom() + "." : ""));
        return liste(utilisateurId);
    }

    /** L'encadrant du projet, ou le remplaçant demandé s'il est parti. */
    private static EncadrantPossible encadrant(Preparation etat, Long demande) {
        if (!etat.encadrantParti()) {
            EncadrantPossible actuel = etat.encadrants().getFirst();
            if (demande != null && !demande.equals(actuel.id())) {
                throw conflit("Un projet repris garde son encadrant, " + actuel.nom() + ", tant que son compte est "
                        + "actif.");
            }
            return actuel;
        }
        if (demande == null) {
            throw conflit(etat.encadrant() + " n'encadre plus de projets : choisissez un remplaçant.");
        }
        return etat.encadrants().stream().filter(e -> e.id().equals(demande)).findFirst()
                .orElseThrow(() -> conflit("Cette personne ne peut pas encadrer ce projet."));
    }

    private static void exigerConfirmations(Preparation etat, List<Membre> choisis, EncadrantPossible encadrant,
            Set<String> donnees) {
        List<Confirmation> exigees = new ArrayList<>(etat.confirmations());
        choisis.stream().map(Membre::confirmation).filter(Objects::nonNull).forEach(exigees::add);
        if (encadrant.confirmation() != null) {
            exigees.add(encadrant.confirmation());
        }
        String manquantes = exigees.stream().filter(c -> !donnees.contains(c.code())).map(Confirmation::texte)
                .collect(Collectors.joining(" "));
        if (!manquantes.isEmpty()) {
            throw conflit("À confirmer avant de reprendre ce projet : " + manquantes);
        }
    }

    /**
     * Annule une reprise faite par erreur, tant que personne n'a travaillé dessus. Le groupe, la copie du
     * sujet et le projet de cette année sont supprimés ; l'ancien projet peut de nouveau être repris.
     */
    public Reprises annuler(Long utilisateurId, Long projetId) {
        AnneeUniversitaire active = verrouiller();
        Projet p = dansLePerimetre(utilisateurId, projetId);
        if (!p.estRepris() || !p.getGroupe().getAnnee().getId().equals(active.getId())) {
            throw introuvable();
        }
        String raison = nonAnnulable(p);
        if (raison != null) {
            throw conflit(raison);
        }
        prevenir(p, true);
        Groupe groupe = p.getGroupe();
        Sujet copie = p.getSujet();
        String filiere = groupe.getFiliere().getCode();
        String noms = Journal.noms(groupe);
        String detail = "« " + copie.getTitre() + " », projet de " + p.getAnneeOrigine() + ".";
        projets.delete(p);
        projets.flush();
        groupes.delete(groupe);
        sujets.delete(copie);
        projets.flush();
        journal.noter(ActionJournal.REPRISE_ANNULEE, utilisateurId, active, filiere, noms, detail);
        return liste(utilisateurId);
    }

    private String nonAnnulable(Projet p) {
        if (projets.aDesLivrables(p.getId())) {
            return "Un livrable est déjà déposé : la reprise ne s'annule plus.";
        }
        if (reunions.existsByProjetId(p.getId())) {
            return "Une réunion est déjà consignée : la reprise ne s'annule plus.";
        }
        if (soutenances.findByProjetId(p.getId()).isPresent() || soutenances.nonPlacee(p.getId())) {
            return "Le projet figure déjà dans le planning des soutenances : la reprise ne s'annule plus.";
        }
        return null;
    }

    private void prevenir(Projet p, boolean annulee) {
        Groupe groupe = p.getGroupe();
        List<Utilisateur> etudiants = groupe.getMembres().stream().map(MembreGroupe::getEtudiant).toList();
        String filiere = groupe.getFiliere().getCode();
        String annee = groupe.getAnnee().getLibelle();
        Utilisateur encadrant = p.getEncadrant();
        for (Utilisateur e : etudiants) {
            String camarade = etudiants.stream().filter(x -> !x.getId().equals(e.getId())).map(RepriseService::nom)
                    .findFirst().orElse(null);
            evenements.publishEvent(new AvisReprise(e.getEmail(), e.getPrenom(), false, annulee, filiere,
                    p.getSujet().getTitre(), annee, p.getAnneeOrigine(), nom(encadrant), camarade));
        }
        evenements.publishEvent(new AvisReprise(encadrant.getEmail(), encadrant.getPrenom(), true, annulee, filiere,
                p.getSujet().getTitre(), annee, p.getAnneeOrigine(), nom(encadrant), Journal.noms(groupe)));
    }

    private AnneeUniversitaire verrouiller() {
        verrouPublication.garderPendantLaTransaction();
        AnneeUniversitaire active = annees.verrouiller(anneeActive().getId()).orElseThrow();
        garde.exigerActive(active.getId());
        return active;
    }

    private Projet projetPasse(Long utilisateurId, Long projetId, AnneeUniversitaire active) {
        Projet p = dansLePerimetre(utilisateurId, projetId);
        if (!ExamenReprise.passee(p.getGroupe().getAnnee(), active)) {
            throw conflit("Ce projet est de l'année " + p.getGroupe().getAnnee().getLibelle()
                    + " : seul un projet d'une année passée se reprend.");
        }
        return p;
    }

    /** Un projet d'une filière de l'utilisateur ; introuvable sinon, pour ne rien révéler des autres. */
    private Projet dansLePerimetre(Long utilisateurId, Long projetId) {
        Set<Long> siennes = perimetre.de(utilisateurId).stream().map(Filiere::getId).collect(Collectors.toSet());
        return projets.findById(projetId).filter(p -> siennes.contains(p.getGroupe().getFiliere().getId()))
                .orElseThrow(RepriseService::introuvable);
    }

    private static String auteurOrigine(Projet p) {
        Utilisateur auteur = p.auteurOrigine();
        return auteur == null ? null : nom(auteur);
    }

    private static String nom(Utilisateur u) {
        return AffectationService.nomComplet(u);
    }

    private AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> conflit(
                "Aucune année universitaire n'est active : un projet se reprend dans l'année active."));
    }

    private static ResponseStatusException introuvable() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Projet introuvable.");
    }

    private static ResponseStatusException invalide(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
