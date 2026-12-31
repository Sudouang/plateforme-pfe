package td.insta.pfe.affectation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.affectation.AffectationDtos.DemandeAjustement;
import td.insta.pfe.affectation.AffectationDtos.ResultatAffectation;
import td.insta.pfe.affectation.EvenementsAffectation.Avis;
import td.insta.pfe.affectation.EvenementsAffectation.AvisEncadrant;
import td.insta.pfe.affectation.EvenementsAffectation.AvisEtudiant;
import td.insta.pfe.affectation.EvenementsAffectation.ProjetConfie;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.BinomeInterditRepository;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.MembreGroupe;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.journal.ActionJournal;
import td.insta.pfe.journal.Journal;
import td.insta.pfe.projet.AnciensEtudiants;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.soutenance.SoutenanceRepository;
import td.insta.pfe.soutenance.StatutSoutenance;
import td.insta.pfe.soutenance.VerrouPublication;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;
import td.insta.pfe.voeu.ListeVoeuxRepository;

/**
 * Ajustement puis publication de l'affectation d'une filière (BF-09, US-24). Le responsable peut
 * donner à un groupe n'importe quel sujet libre de la filière et de sa taille, même hors de ses
 * vœux, ou lui retirer son sujet ; dépasser la capacité d'un encadrant demande sa confirmation.
 * Publier crée les projets et prévient étudiants et encadrants, même s'il reste des groupes sans
 * sujet. Ensuite, chaque ajustement s'applique aussitôt au projet et prévient les intéressés.
 */
@Service
@Transactional
public class PublicationService {

    private final AffectationService affectation;
    private final CampagneAffectationRepository campagnes;
    private final AffectationRepository affectations;
    private final ProjetRepository projets;
    private final ListeVoeuxRepository listes;
    private final SujetRepository sujets;
    private final BinomeInterditRepository interdits;
    private final GroupeRepository groupes;
    private final ProfilEtudiantRepository profils;
    private final AnciensEtudiants anciens;
    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;
    private final ApplicationEventPublisher evenements;
    private final SoutenanceRepository soutenances;
    private final VerrouPublication verrouPublication;
    private final Journal journal;

    public PublicationService(AffectationService affectation, CampagneAffectationRepository campagnes,
            AffectationRepository affectations, ProjetRepository projets, ListeVoeuxRepository listes,
            SujetRepository sujets, BinomeInterditRepository interdits, GroupeRepository groupes,
            ProfilEtudiantRepository profils, AnciensEtudiants anciens, PerimetreFilieres perimetre,
            AnneeUniversitaireRepository annees, UtilisateurRepository utilisateurs,
            ApplicationEventPublisher evenements, SoutenanceRepository soutenances,
            VerrouPublication verrouPublication, Journal journal) {
        this.soutenances = soutenances;
        this.verrouPublication = verrouPublication;
        this.journal = journal;
        this.affectation = affectation;
        this.campagnes = campagnes;
        this.affectations = affectations;
        this.projets = projets;
        this.listes = listes;
        this.sujets = sujets;
        this.interdits = interdits;
        this.groupes = groupes;
        this.profils = profils;
        this.anciens = anciens;
        this.perimetre = perimetre;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
        this.evenements = evenements;
    }

    /** Donne au groupe le sujet demandé, ou lui retire le sien ({@code sujetId} null). */
    public ResultatAffectation ajuster(Long utilisateurId, Long filiereId, Long groupeId, DemandeAjustement demande) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        verrouPublication.garderPendantLaTransaction();
        AnneeUniversitaire annee = annees.verrouiller(affectation.anneeActive().getId()).orElseThrow();
        CampagneAffectation campagne = campagne(filiere, annee);
        Affectation a = affectations.findByCampagneIdAndGroupeId(campagne.getId(), groupeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Groupe introuvable."));
        changer(utilisateurId, campagne, a, demande);
        return affectation.resultat(filiere, annee);
    }

    /**
     * Donne un sujet à un étudiant (seul ou en binôme) qui n'a classé aucun sujet (US-25) : son
     * groupe entre dans le résultat, après les autres, marqué « sans vœux ». Un étudiant seul qui
     * n'avait pas de groupe en reçoit un. Si son projet d'une année passée attend d'être repris, il faut
     * confirmer qu'il y renonce cette année (US-80).
     */
    public ResultatAffectation attribuer(Long utilisateurId, Long filiereId, Long etudiantId,
            DemandeAjustement demande) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        verrouPublication.garderPendantLaTransaction();
        AnneeUniversitaire annee = annees.verrouiller(affectation.anneeActive().getId()).orElseThrow();
        CampagneAffectation campagne = campagne(filiere, annee);
        ProfilEtudiant profil = profils.findById(etudiantId)
                .filter(p -> p.getFiliere().getId().equals(filiere.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Étudiant introuvable."));
        Groupe groupe = groupes.deLEtudiant(etudiantId, annee.getId()).orElse(null);
        if (groupe != null && projets.existsByGroupeIdAndReprisLeIsNotNull(groupe.getId())) {
            throw AffectationService.conflit("Ce groupe reprend un projet d'une année passée : il a déjà son "
                    + "sujet.");
        }
        // US-80 : attribuer un sujet crée le groupe ; la réinscription doit être un choix, gardé au journal.
        anciens.retireDepuis(profil, annee).ifPresent(a -> {
            throw AffectationService.conflit(AffectationService.nomComplet(profil.getUtilisateur())
                    + " a déjà soutenu, en " + a + " : réinscrivez d'abord cet étudiant sur la page « Projets "
                    + "repris ».");
        });
        Affectation existante = groupe == null ? null
                : affectations.findByCampagneIdAndGroupeId(campagne.getId(), groupe.getId()).orElse(null);
        if (existante != null) {
            changer(utilisateurId, campagne, existante, demande);
            return affectation.resultat(filiere, annee);
        }
        if (demande.sujetId() == null) {
            return affectation.resultat(filiere, annee);
        }
        if (groupe == null && !demande.renonce()) {
            exigerSansReprise(profil, annee);
        }
        Groupe cible = groupe != null ? groupe
                : groupes.save(new Groupe(annee, filiere, profil.getUtilisateur()));
        Sujet nouveau = verifier(filiere, annee, cible, null, null, demande);
        Affectation a = Affectation.sansVoeux(campagne, cible, affectations.dernierOrdre(campagne.getId()) + 1,
                affectation.moyenne(cible, annee));
        a.ajuster(nouveau, null);
        campagne.ajouter(a);
        affectations.save(a);
        affectations.flush();
        if (campagne.estPubliee()) {
            appliquer(cible, filiere, null, nouveau);
        }
        journaliser(utilisateurId, campagne, cible, null, nouveau);
        return affectation.resultat(filiere, annee);
    }

    /** US-80 : son ancien projet attend d'être repris ; lui donner un nouveau sujet doit être un choix. */
    private void exigerSansReprise(ProfilEtudiant profil, AnneeUniversitaire annee) {
        anciens.de(List.of(profil.getFiliere().getId()), annee).stream()
                .filter(a -> a.attendUneReprise() && a.etudiantId().equals(profil.getId())).findFirst()
                .ifPresent(a -> {
                    throw AffectationService.conflit("Le projet de " + AffectationService.nomComplet(
                            profil.getUtilisateur()) + ", « " + a.titre() + " » (" + a.annee() + "), attend d'être "
                            + "repris : confirmez pour lui attribuer un nouveau sujet à la place.");
                });
    }

    /** Change le sujet d'une ligne du résultat ; publiée, le projet suit et chacun est prévenu. */
    private void changer(Long utilisateurId, CampagneAffectation campagne, Affectation a,
            DemandeAjustement demande) {
        Filiere filiere = campagne.getFiliere();
        AnneeUniversitaire annee = campagne.getAnnee();
        Sujet ancien = a.getSujet();
        if (Objects.equals(ancien == null ? null : ancien.getId(), demande.sujetId())) {
            return;
        }
        if (campagne.estPubliee()) {
            refuserSiSoutenancePubliee(a.getGroupe(), filiere);
        }
        Sujet nouveau = demande.sujetId() == null ? null
                : verifier(filiere, annee, a.getGroupe(), a.getId(), ancien, demande);
        Long groupeId = a.getGroupe().getId();
        Integer rang = nouveau == null ? null : listes.findByGroupeId(groupeId).flatMap(l -> l.getVoeux().stream()
                .filter(v -> v.getSujet().getId().equals(nouveau.getId())).findFirst()).map(v -> v.getRang())
                .orElse(null);
        a.ajuster(nouveau, rang);
        affectations.flush();
        if (campagne.estPubliee()) {
            appliquer(a.getGroupe(), filiere, ancien, nouveau);
        }
        journaliser(utilisateurId, campagne, a.getGroupe(), ancien, nouveau);
    }

    private void journaliser(Long utilisateurId, CampagneAffectation campagne, Groupe groupe, Sujet ancien,
            Sujet nouveau) {
        journal.noter(ActionJournal.AFFECTATION_AJUSTEE, utilisateurId, campagne.getAnnee(),
                campagne.getFiliere().getCode(), Journal.noms(groupe),
                "Ancien sujet : " + titre(ancien) + ". Nouveau sujet : " + titre(nouveau) + ".");
    }

    private static String titre(Sujet s) {
        return s == null ? "aucun" : "« " + s.getTitre() + " »";
    }

    /**
     * US-45 : le sujet d'un groupe dont la soutenance est publiée ne se change pas et ne se retire
     * pas, car l'encadrant du sujet siège dans le jury (H-26). Tant que le planning est un brouillon,
     * rien ne change : la publication signalera l'encadrant changé.
     *
     * <p>Le verrou de publication est déjà pris, avant celui de l'année : la publication du planning les
     * prend dans cet ordre, et l'ordre inverse ferait attendre l'une l'autre (US-54).
     */
    private void refuserSiSoutenancePubliee(Groupe groupe, Filiere filiere) {
        Projet projet = projets.findByGroupeId(groupe.getId()).orElse(null);
        if (projet != null && soutenances.existsByProjetIdAndStatut(projet.getId(), StatutSoutenance.PLANIFIEE)) {
            throw AffectationService.conflit("La soutenance de ce groupe est publiée dans le planning de "
                    + filiere.getCode() + " : son sujet ne peut plus être changé ni retiré, car l'encadrant du "
                    + "sujet siège dans son jury.");
        }
    }

    /** Publie l'affectation : un projet par groupe pourvu, et un e-mail à chacun. */
    public ResultatAffectation publier(Long utilisateurId, Long filiereId) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        AnneeUniversitaire annee = annees.verrouiller(affectation.anneeActive().getId()).orElseThrow();
        CampagneAffectation campagne = campagne(filiere, annee);
        if (campagne.estPubliee()) {
            throw AffectationService.conflit("L'affectation de " + filiere.getCode() + " est déjà publiée.");
        }
        Utilisateur responsable = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        campagne.publier(responsable);
        Map<Utilisateur, List<ProjetConfie>> parEncadrant = new LinkedHashMap<>();
        for (Affectation a : affectations.findByCampagneIdOrderByOrdre(campagne.getId())) {
            Sujet s = a.getSujet();
            if (s == null) {
                avisGroupe(a.getGroupe(), filiere, Avis.SANS_SUJET, null);
            } else {
                projets.save(new Projet(a.getGroupe(), s));
                avisGroupe(a.getGroupe(), filiere, Avis.PUBLIE, s);
                parEncadrant.computeIfAbsent(s.getAuteur(), u -> new ArrayList<>()).add(confie(s, a.getGroupe()));
            }
        }
        parEncadrant.forEach((encadrant, liste) -> evenements.publishEvent(new AvisEncadrant(encadrant.getEmail(),
                encadrant.getPrenom(), filiere.getCode(), false, liste)));
        campagnes.flush();
        journal.noter(ActionJournal.AFFECTATION_PUBLIEE, utilisateurId, annee, filiere.getCode(), filiere.getNom(),
                AffectationService.bilan(campagne));
        return affectation.resultat(filiere, annee);
    }

    /**
     * Le sujet demandé, s'il convient au groupe ; la capacité ne se dépasse que sur confirmation.
     * {@code ligneId} : la ligne du groupe dans le résultat, null s'il n'en a pas encore.
     */
    private Sujet verifier(Filiere filiere, AnneeUniversitaire annee, Groupe groupe, Long ligneId, Sujet actuel,
            DemandeAjustement demande) {
        Sujet s = sujets.catalogue(annee.getId(), filiere.getId()).stream()
                .filter(x -> x.getId().equals(demande.sujetId())).findFirst()
                .orElseThrow(() -> AffectationService.conflit("Ce sujet n'est pas un sujet validé de "
                        + filiere.getCode() + " pour cette année."));
        int taille = groupe.getMembres().size();
        boolean seuls = interdits.existsByFiliereIdAndAnneeId(filiere.getId(), annee.getId());
        if (s.getNbEtudiants() != taille && !(seuls && taille == 1)) {
            throw AffectationService.conflit("« " + s.getTitre() + " » est prévu pour "
                    + (s.getNbEtudiants() == 1 ? "un étudiant seul" : "un binôme") + " : il ne convient pas à "
                    + (taille == 1 ? "un étudiant seul." : "un binôme."));
        }
        // Les identifiants commencent à 1 : 0 n'écarte aucune ligne.
        if (affectations.existsBySujetIdAndIdNot(s.getId(), ligneId == null ? 0L : ligneId)) {
            throw AffectationService.conflit("« " + s.getTitre() + " » est déjà attribué à un autre groupe.");
        }
        Utilisateur encadrant = s.getAuteur();
        boolean memeEncadrant = actuel != null && actuel.getAuteur().getId().equals(encadrant.getId());
        Integer capacite = affectation.capacites(List.of(encadrant.getId())).get(encadrant.getId());
        long confies = affectation.encadrements(annee).getOrDefault(encadrant.getId(), 0L);
        if (capacite != null && !memeEncadrant && confies >= capacite && !demande.confirme()) {
            throw AffectationService.conflit(AffectationService.nomComplet(encadrant) + " encadre déjà " + confies
                    + " projet" + (confies > 1 ? "s" : "") + " pour une capacité de " + capacite
                    + " : confirmez pour dépasser sa capacité.");
        }
        return s;
    }

    /** Après publication : le projet suit l'ajustement, et chacun est prévenu. */
    private void appliquer(Groupe groupe, Filiere filiere, Sujet ancien, Sujet nouveau) {
        Projet projet = projets.findByGroupeId(groupe.getId()).orElse(null);
        if (nouveau == null) {
            if (projet != null) {
                // US-27 : le travail déposé reste attaché au projet ; on change de sujet, sans le retirer.
                if (projets.aDesLivrables(projet.getId())) {
                    throw AffectationService.conflit("Ce groupe a déjà déposé des livrables : choisissez-lui un "
                            + "autre sujet plutôt que de lui retirer le sien.");
                }
                projets.delete(projet);
            }
            avisGroupe(groupe, filiere, Avis.RETIRE, ancien);
        } else if (projet == null) {
            projets.save(new Projet(groupe, nouveau));
            avisGroupe(groupe, filiere, Avis.ATTRIBUE, nouveau);
        } else {
            projet.changerSujet(nouveau);
            avisGroupe(groupe, filiere, Avis.CHANGE, nouveau);
        }
        projets.flush();
        if (ancien != null) {
            avisEncadrant(ancien.getAuteur(), filiere, true, confie(ancien, groupe));
        }
        if (nouveau != null) {
            avisEncadrant(nouveau.getAuteur(), filiere, false, confie(nouveau, groupe));
        }
    }

    private void avisGroupe(Groupe groupe, Filiere filiere, Avis avis, Sujet s) {
        List<MembreGroupe> membres = groupe.getMembres();
        for (MembreGroupe m : membres) {
            Utilisateur u = m.getEtudiant();
            String camarade = membres.stream().map(MembreGroupe::getEtudiant).filter(x -> !x.getId().equals(u.getId()))
                    .map(AffectationService::nomComplet).findFirst().orElse(null);
            evenements.publishEvent(new AvisEtudiant(u.getEmail(), u.getPrenom(), filiere.getCode(), avis,
                    s == null ? null : s.getTitre(), s == null ? null : AffectationService.nomComplet(s.getAuteur()),
                    s == null ? null : s.getEntreprise(), camarade));
        }
    }

    private void avisEncadrant(Utilisateur encadrant, Filiere filiere, boolean retrait, ProjetConfie projet) {
        evenements.publishEvent(new AvisEncadrant(encadrant.getEmail(), encadrant.getPrenom(), filiere.getCode(),
                retrait, List.of(projet)));
    }

    private static ProjetConfie confie(Sujet s, Groupe groupe) {
        return new ProjetConfie(s.getTitre(), groupe.getMembres().stream().map(MembreGroupe::getEtudiant)
                .map(AffectationService::nomComplet).collect(Collectors.joining(" et ")));
    }

    private CampagneAffectation campagne(Filiere filiere, AnneeUniversitaire annee) {
        return campagnes.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId())
                .orElseThrow(() -> AffectationService.conflit("Lancez d'abord l'affectation de "
                        + filiere.getCode() + "."));
    }
}
