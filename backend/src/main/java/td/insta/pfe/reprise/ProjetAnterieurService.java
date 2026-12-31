package td.insta.pfe.reprise;

import java.time.Clock;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.affectation.AffectationService;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.binome.BinomeService;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.commun.Textes;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.compte.ProfilExterne;
import td.insta.pfe.compte.ProfilExterneRepository;
import td.insta.pfe.journal.ActionJournal;
import td.insta.pfe.journal.Journal;
import td.insta.pfe.projet.AnciensEtudiants;
import td.insta.pfe.projet.AnciensEtudiants.Ancien;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.reprise.RepriseDtos.Candidats;
import td.insta.pfe.reprise.RepriseDtos.DemandeAnterieur;
import td.insta.pfe.reprise.RepriseDtos.EncadrantPossible;
import td.insta.pfe.reprise.RepriseDtos.Membre;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Un projet commencé avant la plateforme et pas encore soutenu (US-80) : le responsable le décrit dans un
 * petit formulaire, et il continue dans l'année active comme un projet repris, sans projet d'origine.
 */
@Service
@Transactional
public class ProjetAnterieurService {

    private final AnneeReprise annee;
    private final ExamenReprise examen;
    private final RepriseService reprises;
    private final PerimetreFilieres perimetre;
    private final AnciensEtudiants anciens;
    private final ProfilEtudiantRepository profils;
    private final ProfilExterneRepository externes;
    private final GroupeRepository groupes;
    private final BinomeService binomes;
    private final SujetRepository sujets;
    private final ProjetRepository projets;
    private final UtilisateurRepository utilisateurs;
    private final Journal journal;
    private final Clock horloge;

    ProjetAnterieurService(AnneeReprise annee, ExamenReprise examen, RepriseService reprises,
            PerimetreFilieres perimetre, AnciensEtudiants anciens, ProfilEtudiantRepository profils,
            ProfilExterneRepository externes, GroupeRepository groupes, BinomeService binomes, SujetRepository sujets,
            ProjetRepository projets, UtilisateurRepository utilisateurs, Journal journal, Clock horloge) {
        this.annee = annee;
        this.examen = examen;
        this.reprises = reprises;
        this.perimetre = perimetre;
        this.anciens = anciens;
        this.profils = profils;
        this.externes = externes;
        this.groupes = groupes;
        this.binomes = binomes;
        this.sujets = sujets;
        this.projets = projets;
        this.utilisateurs = utilisateurs;
        this.journal = journal;
        this.horloge = horloge;
    }

    /**
     * Les étudiants et les encadrants possibles. Un étudiant qui a déjà un projet dans la plateforme, dans
     * cette filière, n'y figure pas : son projet se reprend, ou il a déjà soutenu.
     */
    @Transactional(readOnly = true)
    public Candidats candidats(Long utilisateurId, Long filiereId) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        AnneeUniversitaire active = annee.active();
        Set<Long> exclus = anciens.de(List.of(filiereId), active).stream().map(Ancien::etudiantId)
                .collect(Collectors.toCollection(HashSet::new));
        exclus.addAll(groupes.etudiantsEnBinomeComplet(active.getId()));
        List<Membre> etudiants = profils.findByFiliereId(filiereId).stream()
                .filter(p -> !exclus.contains(p.getId()))
                .map(p -> examen.nouveau(p, active)).filter(m -> m.refus() == null)
                .sorted(Comparator.comparing((Membre m) -> Textes.normaliser(m.nom()))).toList();
        return new Candidats(filiere.getId(), filiere.getCode(), active.getLibelle(), etudiants,
                examen.tousLesEncadrants(active), examen.effetSurPlanning(filiere, active));
    }

    public void ajouter(Long utilisateurId, Long filiereId, DemandeAnterieur demande) {
        AnneeUniversitaire active = annee.verrouiller();
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        exigerPassee(demande.annee(), active);
        List<ProfilEtudiant> choisis = profils.findAllById(demande.etudiants()).stream()
                .filter(p -> p.getFiliere().getId().equals(filiereId)).toList();
        if (choisis.size() != demande.etudiants().size()) {
            throw AnneeReprise.introuvable("Un des étudiants choisis n'est pas inscrit en " + filiere.getCode() + ".");
        }
        List<Membre> membres = choisis.stream().map(p -> examen.nouveau(p, active)).toList();
        RepriseService.exigerSansRefus(membres);
        EncadrantPossible encadrant = examen.tousLesEncadrants(active).stream()
                .filter(e -> e.id().equals(demande.encadrantId())).findFirst()
                .orElseThrow(() -> AnneeReprise.conflit("Cette personne ne peut pas encadrer ce projet."));
        RepriseService.exigerConfirmations(List.of(), membres, encadrant, demande.confirmations());

        List<Utilisateur> etudiants = choisis.stream().map(ProfilEtudiant::getUtilisateur).toList();
        binomes.quitterPourReprise(etudiants, active);
        Groupe groupe = groupes.save(Groupe.repris(active, filiere, etudiants));
        String entreprise = externes.findById(encadrant.id()).map(ProfilExterne::getEntreprise).orElse(null);
        Sujet sujet = sujets.save(Sujet.anterieur(utilisateurs.getReferenceById(encadrant.id()), active,
                new Sujet.Contenu(demande.titre().strip(), demande.description().strip(),
                        "Non renseignés : projet commencé en " + demande.annee() + ", avant la plateforme.", null,
                        demande.domaine().strip(), etudiants.size(), List.of(filiere), List.of()),
                entreprise));
        Projet projet = projets.saveAndFlush(Projet.anterieur(demande.annee(), groupe, sujet,
                utilisateurs.getReferenceById(utilisateurId), horloge.instant()));
        reprises.prevenir(projet, false);
        journal.noter(ActionJournal.PROJET_ANTERIEUR_AJOUTE, utilisateurId, active, filiere.getCode(),
                Journal.noms(groupe), "« " + sujet.getTitre() + " », commencé en " + demande.annee()
                        + ". Encadrant : " + encadrant.nom() + ".");
    }

    /** « 2023-2024 » : deux années qui se suivent, avant l'année active. */
    private static void exigerPassee(String libelle, AnneeUniversitaire active) {
        int debut = Integer.parseInt(libelle.substring(0, 4));
        if (Integer.parseInt(libelle.substring(5)) != debut + 1) {
            throw AnneeReprise.invalide("L'année doit s'écrire comme 2023-2024.");
        }
        if (libelle.compareTo(active.getLibelle()) >= 0) {
            throw AnneeReprise.invalide("Le projet doit avoir commencé avant " + active.getLibelle() + ".");
        }
    }
}
