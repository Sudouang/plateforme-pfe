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
import td.insta.pfe.binome.MembreGroupe;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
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
    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;
    private final ApplicationEventPublisher evenements;

    public PublicationService(AffectationService affectation, CampagneAffectationRepository campagnes,
            AffectationRepository affectations, ProjetRepository projets, ListeVoeuxRepository listes,
            SujetRepository sujets, BinomeInterditRepository interdits, PerimetreFilieres perimetre,
            AnneeUniversitaireRepository annees, UtilisateurRepository utilisateurs,
            ApplicationEventPublisher evenements) {
        this.affectation = affectation;
        this.campagnes = campagnes;
        this.affectations = affectations;
        this.projets = projets;
        this.listes = listes;
        this.sujets = sujets;
        this.interdits = interdits;
        this.perimetre = perimetre;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
        this.evenements = evenements;
    }

    /** Donne au groupe le sujet demandé, ou lui retire le sien ({@code sujetId} null). */
    public ResultatAffectation ajuster(Long utilisateurId, Long filiereId, Long groupeId, DemandeAjustement demande) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        AnneeUniversitaire annee = annees.verrouiller(affectation.anneeActive().getId()).orElseThrow();
        CampagneAffectation campagne = campagne(filiere, annee);
        Affectation a = affectations.findByCampagneIdAndGroupeId(campagne.getId(), groupeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Groupe introuvable."));
        Sujet ancien = a.getSujet();
        if (Objects.equals(ancien == null ? null : ancien.getId(), demande.sujetId())) {
            return affectation.resultat(filiere, annee);
        }
        Sujet nouveau = demande.sujetId() == null ? null : verifier(filiere, annee, a, demande);
        Integer rang = nouveau == null ? null : listes.findByGroupeId(groupeId).flatMap(l -> l.getVoeux().stream()
                .filter(v -> v.getSujet().getId().equals(nouveau.getId())).findFirst()).map(v -> v.getRang())
                .orElse(null);
        a.ajuster(nouveau, rang);
        affectations.flush();
        if (campagne.estPubliee()) {
            appliquer(a.getGroupe(), filiere, ancien, nouveau);
        }
        return affectation.resultat(filiere, annee);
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
        return affectation.resultat(filiere, annee);
    }

    /** Le sujet demandé, s'il convient au groupe ; la capacité ne se dépasse que sur confirmation. */
    private Sujet verifier(Filiere filiere, AnneeUniversitaire annee, Affectation a, DemandeAjustement demande) {
        Sujet s = sujets.catalogue(annee.getId(), filiere.getId()).stream()
                .filter(x -> x.getId().equals(demande.sujetId())).findFirst()
                .orElseThrow(() -> AffectationService.conflit("Ce sujet n'est pas un sujet validé de "
                        + filiere.getCode() + " pour cette année."));
        int taille = a.getGroupe().getMembres().size();
        boolean seuls = interdits.existsByFiliereIdAndAnneeId(filiere.getId(), annee.getId());
        if (s.getNbEtudiants() != taille && !(seuls && taille == 1)) {
            throw AffectationService.conflit("« " + s.getTitre() + " » est prévu pour "
                    + (s.getNbEtudiants() == 1 ? "un étudiant seul" : "un binôme") + " : il ne convient pas à "
                    + (taille == 1 ? "un étudiant seul." : "un binôme."));
        }
        if (affectations.existsBySujetIdAndIdNot(s.getId(), a.getId())) {
            throw AffectationService.conflit("« " + s.getTitre() + " » est déjà attribué à un autre groupe.");
        }
        Utilisateur encadrant = s.getAuteur();
        boolean memeEncadrant = a.getSujet() != null && a.getSujet().getAuteur().getId().equals(encadrant.getId());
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
