package td.insta.pfe.affectation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.affectation.AffectationDtos.Etudiant;
import td.insta.pfe.affectation.AffectationDtos.FiliereAffectation;
import td.insta.pfe.affectation.AffectationDtos.Filieres;
import td.insta.pfe.affectation.AffectationDtos.Lancement;
import td.insta.pfe.affectation.AffectationDtos.LigneAffectation;
import td.insta.pfe.affectation.AffectationDtos.ResultatAffectation;
import td.insta.pfe.affectation.AffectationDtos.SujetAffecte;
import td.insta.pfe.affectation.AlgorithmeAffectation.Candidat;
import td.insta.pfe.affectation.AlgorithmeAffectation.Choix;
import td.insta.pfe.affectation.AlgorithmeAffectation.Offre;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.MembreGroupe;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.Textes;
import td.insta.pfe.compte.MoyenneEtudiant;
import td.insta.pfe.compte.MoyenneEtudiantRepository;
import td.insta.pfe.compte.ProfilEnseignant;
import td.insta.pfe.compte.ProfilEnseignantRepository;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;
import td.insta.pfe.voeu.CalendrierVoeux;
import td.insta.pfe.voeu.CalendrierVoeuxRepository;
import td.insta.pfe.voeu.CalendrierVoeuxService;
import td.insta.pfe.voeu.ListeVoeux;
import td.insta.pfe.voeu.ListeVoeuxRepository;
import td.insta.pfe.voeu.Voeu;
import td.insta.pfe.voeu.VoeuxRouverts;

/**
 * Affectation automatique des sujets d'une filière (BF-08, US-23), lancée par son responsable (ou
 * l'administrateur) une fois la date limite des vœux passée. Les groupes passent par ordre de
 * mérite ; chacun reçoit son meilleur vœu encore libre, dans la limite de la capacité d'encadrement
 * de l'enseignant, comptée sur toutes les filières. Un sujet d'entreprise n'est limité que par
 * lui-même. Relancer remplace le résultat précédent ; rouvrir les vœux l'efface.
 */
@Service
@Transactional
public class AffectationService {

    /** Graines entre 0 et 2^53 : un navigateur les lit sans arrondi, pour pouvoir les rejouer. */
    static final long GRAINE_MAX = 1L << 53;

    /** Nombre de noms cités quand des moyennes manquent. */
    static final int NOMS_CITES = 5;

    private static final Comparator<ProfilEtudiant> ORDRE_ALPHABETIQUE = Comparator
            .comparing((ProfilEtudiant p) -> Textes.normaliser(p.getUtilisateur().getNom()))
            .thenComparing(p -> Textes.normaliser(p.getUtilisateur().getPrenom()))
            .thenComparing(ProfilEtudiant::getMatricule);

    private final CampagneAffectationRepository campagnes;
    private final AffectationRepository affectations;
    private final ListeVoeuxRepository listes;
    private final CalendrierVoeuxRepository calendriers;
    private final SujetRepository sujets;
    private final MoyenneEtudiantRepository moyennes;
    private final ProfilEtudiantRepository profilsEtudiants;
    private final ProfilEnseignantRepository profilsEnseignants;
    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;
    private final SecureRandom hasard = new SecureRandom();

    public AffectationService(CampagneAffectationRepository campagnes, AffectationRepository affectations,
            ListeVoeuxRepository listes, CalendrierVoeuxRepository calendriers, SujetRepository sujets,
            MoyenneEtudiantRepository moyennes, ProfilEtudiantRepository profilsEtudiants,
            ProfilEnseignantRepository profilsEnseignants, PerimetreFilieres perimetre,
            AnneeUniversitaireRepository annees, UtilisateurRepository utilisateurs) {
        this.campagnes = campagnes;
        this.affectations = affectations;
        this.listes = listes;
        this.calendriers = calendriers;
        this.sujets = sujets;
        this.moyennes = moyennes;
        this.profilsEtudiants = profilsEtudiants;
        this.profilsEnseignants = profilsEnseignants;
        this.perimetre = perimetre;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
    }

    @Transactional(readOnly = true)
    public Filieres filieres(Long utilisateurId) {
        AnneeUniversitaire annee = anneeActive();
        Map<Long, CalendrierVoeux> parFiliere = calendriers.findByAnneeId(annee.getId()).stream()
                .collect(Collectors.toMap(c -> c.getFiliere().getId(), Function.identity()));
        Map<Long, Long> avecVoeux = new HashMap<>();
        listes.groupesAvecVoeuxParFiliere(annee.getId()).forEach(l -> avecVoeux.put((Long) l[0], (Long) l[1]));
        Map<Long, CampagneAffectation> lancees = campagnes.findByAnneeId(annee.getId()).stream()
                .collect(Collectors.toMap(c -> c.getFiliere().getId(), Function.identity()));
        Map<Long, long[]> bilans = new HashMap<>();
        affectations.bilans(annee.getId())
                .forEach(b -> bilans.put((Long) b[0], new long[] {(Long) b[1], (Long) b[2]}));
        return new Filieres(annee.getLibelle(), perimetre.de(utilisateurId).stream().map(f -> {
            CalendrierVoeux c = parFiliere.get(f.getId());
            CampagneAffectation campagne = lancees.get(f.getId());
            long[] bilan = campagne == null ? new long[2] : bilans.getOrDefault(campagne.getId(), new long[2]);
            return new FiliereAffectation(f.getId(), f.getCode(), f.getNom(), c == null ? null : c.getDateLimite(),
                    CalendrierVoeuxService.clos(c), avecVoeux.getOrDefault(f.getId(), 0L),
                    campagne == null ? null : campagne.getLanceeLe(), bilan[0], bilan[1] - bilan[0]);
        }).toList());
    }

    @Transactional(readOnly = true)
    public ResultatAffectation resultat(Long utilisateurId, Long filiereId) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        return resultat(filiere, anneeActive());
    }

    /** Lance (ou relance) l'affectation de la filière et renvoie son résultat. */
    public ResultatAffectation lancer(Long utilisateurId, Long filiereId) {
        long debut = System.nanoTime();
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        AnneeUniversitaire annee = annees.verrouiller(anneeActive().getId()).orElseThrow();
        CalendrierVoeux calendrier = calendriers.findByFiliereIdAndAnneeId(filiereId, annee.getId()).orElse(null);
        if (calendrier == null) {
            throw conflit("Fixez d'abord la date limite des vœux de " + filiere.getCode()
                    + " : l'affectation se lance une fois les vœux clos.");
        }
        if (!CalendrierVoeuxService.clos(calendrier)) {
            throw conflit("Les vœux de " + filiere.getCode() + " sont ouverts jusqu'au "
                    + Formats.date(calendrier.getDateLimite())
                    + " inclus : l'affectation se lance une fois cette date passée.");
        }
        List<ListeVoeux> candidates = listesNonVides(filiereId, annee);
        if (candidates.isEmpty()) {
            throw conflit("Aucun groupe de " + filiere.getCode() + " n'a classé de sujets : rien à affecter.");
        }
        Map<Long, ProfilEtudiant> etudiants = etudiants(filiereId);
        Map<Long, BigDecimal> notes = moyennes(annee, candidates);
        List<Etudiant> manquantes = manquantes(candidates, notes, etudiants);
        if (!manquantes.isEmpty()) {
            throw conflit(messageManquantes(manquantes));
        }

        campagnes.findByFiliereIdAndAnneeId(filiereId, annee.getId()).ifPresent(c -> {
            campagnes.delete(c);
            campagnes.flush();
        });
        long graine = hasard.nextLong(GRAINE_MAX);
        List<Choix> choix = AlgorithmeAffectation.affecter(
                candidates.stream().map(l -> new Candidat(l.getGroupe().getId(), moyenne(l.getGroupe(), notes),
                        l.getVoeux().stream().map(v -> v.getSujet().getId()).toList())).toList(),
                offre(filiere, annee), graine);

        Utilisateur auteur = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        CampagneAffectation campagne = new CampagneAffectation(filiere, annee, graine, auteur);
        Map<Long, Groupe> groupes = candidates.stream().map(ListeVoeux::getGroupe)
                .collect(Collectors.toMap(Groupe::getId, Function.identity()));
        Map<Long, Sujet> parSujet = candidates.stream().flatMap(l -> l.getVoeux().stream()).map(Voeu::getSujet)
                .collect(Collectors.toMap(Sujet::getId, Function.identity(), (a, b) -> a));
        for (Choix c : choix) {
            campagne.ajouter(new Affectation(campagne, groupes.get(c.groupeId()), c.ordre(), c.moyenne(),
                    c.sujetId() == null ? null : parSujet.get(c.sujetId()), c.rangVoeu()));
        }
        campagne.terminer((System.nanoTime() - debut) / 1_000_000);
        campagnes.saveAndFlush(campagne);
        return resultat(filiere, annee);
    }

    /** Les vœux rouvrent : l'affectation lancée sur les anciens ne vaut plus. */
    @EventListener
    public void voeuxRouverts(VoeuxRouverts e) {
        campagnes.findByFiliereIdAndAnneeId(e.filiereId(), e.anneeId()).ifPresent(c -> {
            campagnes.delete(c);
            campagnes.flush();
        });
    }

    /**
     * Sujets ouverts à la filière et pas encore attribués ailleurs, avec les places restantes de
     * chaque enseignant : sa capacité moins les projets que lui confient déjà les autres filières.
     */
    private Offre offre(Filiere filiere, AnneeUniversitaire annee) {
        Set<Long> pris = new HashSet<>(affectations.sujetsPrisAilleurs(annee.getId(), filiere.getId()));
        List<Sujet> ouverts = sujets.catalogue(annee.getId(), filiere.getId()).stream()
                .filter(s -> !pris.contains(s.getId())).toList();
        Set<Long> auteurs = ouverts.stream().map(s -> s.getAuteur().getId()).collect(Collectors.toSet());
        Map<Long, Integer> capacites = profilsEnseignants.findByIdIn(auteurs).stream()
                .collect(Collectors.toMap(ProfilEnseignant::getId, ProfilEnseignant::getCapaciteEncadrement));
        Map<Long, Long> dejaConfies = new HashMap<>();
        affectations.encadrementsAilleurs(annee.getId(), filiere.getId())
                .forEach(e -> dejaConfies.put((Long) e[0], (Long) e[1]));
        Map<Long, Integer> places = new HashMap<>();
        capacites.forEach((id, capacite) -> places.put(id,
                (int) Math.max(0, capacite - dejaConfies.getOrDefault(id, 0L))));
        Map<Long, Long> encadrants = new HashMap<>();
        ouverts.stream().filter(s -> capacites.containsKey(s.getAuteur().getId()))
                .forEach(s -> encadrants.put(s.getId(), s.getAuteur().getId()));
        return new Offre(ouverts.stream().map(Sujet::getId).collect(Collectors.toSet()), encadrants, places);
    }

    private ResultatAffectation resultat(Filiere filiere, AnneeUniversitaire annee) {
        CalendrierVoeux calendrier = calendriers.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId())
                .orElse(null);
        List<ListeVoeux> candidates = listesNonVides(filiere.getId(), annee);
        Map<Long, ProfilEtudiant> etudiants = etudiants(filiere.getId());
        Map<Long, BigDecimal> notes = moyennes(annee, candidates);
        Map<Long, Integer> nbVoeux = candidates.stream()
                .collect(Collectors.toMap(l -> l.getGroupe().getId(), l -> l.getVoeux().size()));
        CampagneAffectation campagne = campagnes.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId())
                .orElse(null);
        Lancement lancement = campagne == null ? null
                : new Lancement(nomComplet(campagne.getLanceePar()), campagne.getLanceeLe(), campagne.getGraine(),
                        campagne.getDureeMs());
        List<LigneAffectation> lignes = campagne == null ? List.of()
                : affectations.findByCampagneIdOrderByOrdre(campagne.getId()).stream()
                        .map(a -> new LigneAffectation(a.getOrdre(), a.getGroupe().getId(),
                                membres(a.getGroupe(), etudiants), a.getMoyenne(), sujet(a.getSujet()),
                                a.getRangVoeu(), nbVoeux.getOrDefault(a.getGroupe().getId(), 0)))
                        .toList();
        Set<Long> avecVoeux = candidates.stream().flatMap(l -> l.getGroupe().getMembres().stream())
                .map(m -> m.getEtudiant().getId()).collect(Collectors.toSet());
        List<Etudiant> sansVoeux = etudiants.values().stream().filter(p -> !avecVoeux.contains(p.getId()))
                .sorted(ORDRE_ALPHABETIQUE).map(AffectationService::etudiant).toList();
        return new ResultatAffectation(annee.getLibelle(), filiere.getId(), filiere.getCode(), filiere.getNom(),
                calendrier == null ? null : calendrier.getDateLimite(), CalendrierVoeuxService.clos(calendrier),
                candidates.size(), manquantes(candidates, notes, etudiants), lancement, lignes, sansVoeux);
    }

    private List<ListeVoeux> listesNonVides(Long filiereId, AnneeUniversitaire annee) {
        return listes.deLaFiliere(filiereId, annee.getId()).stream().filter(l -> !l.getVoeux().isEmpty())
                .sorted(Comparator.comparing(l -> l.getGroupe().getId())).toList();
    }

    private Map<Long, ProfilEtudiant> etudiants(Long filiereId) {
        return profilsEtudiants.findByFiliereId(filiereId).stream()
                .collect(Collectors.toMap(ProfilEtudiant::getId, Function.identity()));
    }

    /** Moyenne de l'année de chaque membre des groupes candidats. */
    private Map<Long, BigDecimal> moyennes(AnneeUniversitaire annee, List<ListeVoeux> candidates) {
        List<Long> membres = candidates.stream().flatMap(l -> l.getGroupe().getMembres().stream())
                .map(m -> m.getEtudiant().getId()).toList();
        if (membres.isEmpty()) {
            return Map.of();
        }
        return moyennes.deLAnnee(annee.getId(), membres).stream()
                .collect(Collectors.toMap(MoyenneEtudiant::getEtudiantId, MoyenneEtudiant::getMoyenne));
    }

    /** Membres des groupes candidats qui n'ont pas de moyenne, par ordre alphabétique. */
    private static List<Etudiant> manquantes(List<ListeVoeux> candidates, Map<Long, BigDecimal> notes,
            Map<Long, ProfilEtudiant> etudiants) {
        return candidates.stream().flatMap(l -> l.getGroupe().getMembres().stream())
                .map(m -> m.getEtudiant().getId()).filter(id -> !notes.containsKey(id)).map(etudiants::get)
                .filter(Objects::nonNull).sorted(ORDRE_ALPHABETIQUE).map(AffectationService::etudiant).toList();
    }

    static String messageManquantes(List<Etudiant> manquantes) {
        int n = manquantes.size();
        String noms = manquantes.stream().limit(NOMS_CITES).map(Etudiant::nom).collect(Collectors.joining(", "));
        return (n == 1 ? "Un étudiant ayant formulé des vœux n'a pas de moyenne : "
                : n + " étudiants ayant formulé des vœux n'ont pas de moyenne : ") + noms
                + (n > NOMS_CITES ? " et " + (n - NOMS_CITES) + " autre" + (n - NOMS_CITES > 1 ? "s" : "") : "")
                + (n == 1 ? ". Saisissez-la ou importez-la" : ". Saisissez-les ou importez-les")
                + " avant de lancer l'affectation.";
    }

    /** Moyenne du groupe : celle de ses membres, à trois décimales (un binôme peut tomber sur un demi-centième). */
    private static BigDecimal moyenne(Groupe groupe, Map<Long, BigDecimal> notes) {
        List<MembreGroupe> membres = groupe.getMembres();
        BigDecimal somme = membres.stream().map(m -> notes.get(m.getEtudiant().getId()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return somme.divide(BigDecimal.valueOf(membres.size()), 3, RoundingMode.HALF_UP);
    }

    private static List<Etudiant> membres(Groupe groupe, Map<Long, ProfilEtudiant> etudiants) {
        List<Etudiant> liste = new ArrayList<>();
        for (MembreGroupe m : groupe.getMembres()) {
            ProfilEtudiant p = etudiants.get(m.getEtudiant().getId());
            liste.add(p == null ? new Etudiant(nomComplet(m.getEtudiant()), null) : etudiant(p));
        }
        return liste;
    }

    private static Etudiant etudiant(ProfilEtudiant p) {
        return new Etudiant(nomComplet(p.getUtilisateur()), p.getMatricule());
    }

    private static SujetAffecte sujet(Sujet s) {
        return s == null ? null
                : new SujetAffecte(s.getId(), s.getTitre(), nomComplet(s.getAuteur()), s.getEntreprise());
    }

    private static String nomComplet(Utilisateur u) {
        return u.getPrenom() + " " + u.getNom();
    }

    private AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> conflit("Aucune année universitaire n'est active."));
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
