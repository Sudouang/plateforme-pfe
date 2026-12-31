package td.insta.pfe.affectation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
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

import td.insta.pfe.affectation.AffectationDtos.AReprendre;
import td.insta.pfe.affectation.AffectationDtos.Etudiant;
import td.insta.pfe.affectation.AffectationDtos.FiliereAffectation;
import td.insta.pfe.affectation.AffectationDtos.Filieres;
import td.insta.pfe.affectation.AffectationDtos.Lancement;
import td.insta.pfe.affectation.AffectationDtos.LigneAffectation;
import td.insta.pfe.affectation.AffectationDtos.Publication;
import td.insta.pfe.affectation.AffectationDtos.ResultatAffectation;
import td.insta.pfe.affectation.AffectationDtos.SansVoeux;
import td.insta.pfe.affectation.AffectationDtos.Statistiques;
import td.insta.pfe.affectation.AffectationDtos.SujetAffecte;
import td.insta.pfe.affectation.AffectationDtos.SujetLibre;
import td.insta.pfe.affectation.AlgorithmeAffectation.Candidat;
import td.insta.pfe.affectation.AlgorithmeAffectation.Choix;
import td.insta.pfe.affectation.AlgorithmeAffectation.Offre;
import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.BinomeInterditRepository;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.MembreGroupe;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.Textes;
import td.insta.pfe.compte.MoyenneEtudiant;
import td.insta.pfe.compte.MoyenneEtudiantRepository;
import td.insta.pfe.compte.ProfilEnseignant;
import td.insta.pfe.compte.ProfilEnseignantRepository;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.journal.ActionJournal;
import td.insta.pfe.journal.Journal;
import td.insta.pfe.projet.AnciensEtudiants;
import td.insta.pfe.projet.AnciensEtudiants.Ancien;
import td.insta.pfe.projet.ProjetRepository;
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
 * lui-même. Relancer remplace le résultat précédent ; rouvrir les vœux l'efface. Le résultat porte
 * ses statistiques (US-25) : rang de vœu obtenu, groupes et étudiants restés sans sujet.
 */
@Service
@Transactional
public class AffectationService {

    /** Graines entre 0 et 2^53 : un navigateur les lit sans arrondi, pour pouvoir les rejouer. */
    static final long GRAINE_MAX = 1L << 53;

    /** Nombre de noms cités quand des moyennes manquent. */
    static final int NOMS_CITES = 5;

    /** Un groupe classe au plus 5 sujets. */
    static final int RANGS = 5;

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
    private final BinomeInterditRepository interdits;
    private final GroupeRepository groupes;
    private final Journal journal;
    private final ProjetRepository projets;
    private final AnciensEtudiants anciens;
    private final SecureRandom hasard = new SecureRandom();

    public AffectationService(CampagneAffectationRepository campagnes, AffectationRepository affectations,
            ListeVoeuxRepository listes, CalendrierVoeuxRepository calendriers, SujetRepository sujets,
            MoyenneEtudiantRepository moyennes, ProfilEtudiantRepository profilsEtudiants,
            ProfilEnseignantRepository profilsEnseignants, PerimetreFilieres perimetre,
            AnneeUniversitaireRepository annees, UtilisateurRepository utilisateurs,
            BinomeInterditRepository interdits, GroupeRepository groupes, Journal journal,
            ProjetRepository projets, AnciensEtudiants anciens) {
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
        this.interdits = interdits;
        this.groupes = groupes;
        this.journal = journal;
        this.projets = projets;
        this.anciens = anciens;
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
        affectations.bilans(annee.getId()).forEach(b -> bilans.put((Long) b[0],
                new long[] {(Long) b[1], (Long) b[2], (Long) b[3], (Long) b[4]}));
        Map<Long, Long> pourvus = new HashMap<>();
        affectations.etudiantsAffectes(annee.getId()).forEach(e -> pourvus.put((Long) e[0], (Long) e[1]));
        Map<Long, Long> effectifs = new HashMap<>();
        profilsEtudiants.effectifs().forEach(e -> effectifs.put((Long) e[0], (Long) e[1]));
        Map<Long, Long> repris = projets.etudiantsRepris(annee.getId()).stream()
                .collect(Collectors.groupingBy(r -> (Long) r[0], Collectors.counting()));
        List<Filiere> siennes = perimetre.de(utilisateurId);
        // US-80 : sans ceux qui ont soutenu ; un projet qui attend d'être repris ne donne pas encore de sujet.
        anciens.de(siennes.stream().map(Filiere::getId).toList(), annee).stream().filter(Ancien::estRetire)
                .forEach(a -> effectifs.merge(a.filiereId(), -1L, Long::sum));
        return new Filieres(annee.getLibelle(), siennes.stream().map(f -> {
            CalendrierVoeux c = parFiliere.get(f.getId());
            CampagneAffectation campagne = lancees.get(f.getId());
            long[] bilan = campagne == null ? new long[4] : bilans.getOrDefault(campagne.getId(), new long[4]);
            return new FiliereAffectation(f.getId(), f.getCode(), f.getNom(), c == null ? null : c.getDateLimite(),
                    CalendrierVoeuxService.clos(c), avecVoeux.getOrDefault(f.getId(), 0L),
                    campagne == null ? null : campagne.getLanceeLe(), bilan[0], bilan[1] - bilan[0],
                    campagne == null ? null : campagne.getPublieeLe(),
                    campagne == null ? null : pourcentage(bilan[3], (int) bilan[2]),
                    campagne == null ? null
                            : effectifs.getOrDefault(f.getId(), 0L) - pourvus.getOrDefault(campagne.getId(), 0L)
                                    - repris.getOrDefault(f.getId(), 0L));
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
        if (campagnes.findByFiliereIdAndAnneeId(filiereId, annee.getId()).filter(CampagneAffectation::estPubliee)
                .isPresent()) {
            throw conflit("L'affectation de " + filiere.getCode() + " est publiée : elle ne se relance plus. "
                    + "Ajustez les groupes un par un.");
        }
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
        Map<Long, ProfilEtudiant> etudiants = etudiants(filiereId, annee);
        Map<Long, BigDecimal> notes = moyennes(annee, candidates);
        List<Etudiant> manquantes = manquantes(candidates, notes, etudiants);
        if (!manquantes.isEmpty()) {
            throw conflit(messageManquantes(manquantes));
        }

        CampagneAffectation precedente = campagnes.findByFiliereIdAndAnneeId(filiereId, annee.getId()).orElse(null);
        if (precedente != null) {
            campagnes.delete(precedente);
            campagnes.flush();
        }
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
        journal.noter(precedente == null ? ActionJournal.AFFECTATION_LANCEE : ActionJournal.AFFECTATION_RELANCEE,
                utilisateurId, annee, filiere.getCode(), filiere.getNom(), bilan(campagne));
        return resultat(filiere, annee);
    }

    /**
     * Les vœux rouvrent : l'affectation lancée sur les anciens ne vaut plus. Une affectation publiée
     * a créé des projets : les vœux ne rouvrent plus (l'exception annule le changement de date).
     */
    @EventListener
    public void voeuxRouverts(VoeuxRouverts e) {
        campagnes.findByFiliereIdAndAnneeId(e.filiereId(), e.anneeId()).ifPresent(c -> {
            if (c.estPubliee()) {
                throw conflit("L'affectation de " + c.getFiliere().getCode()
                        + " est publiée : les vœux ne peuvent plus être rouverts.");
            }
            String groupesEffaces = Journal.nombre(c.getAffectations().size(), "groupe");
            campagnes.delete(c);
            campagnes.flush();
            journal.noter(ActionJournal.AFFECTATION_ANNULEE, e.auteurId(), c.getAnnee(), c.getFiliere().getCode(),
                    c.getFiliere().getNom(), "Les vœux ont rouvert. " + groupesEffaces + ".");
        });
    }

    /** « 12 groupes, dont 10 avec un sujet. » : le journal ne donne pas une ligne par groupe (US-55). */
    static String bilan(CampagneAffectation campagne) {
        List<Affectation> lignes = campagne.getAffectations();
        return Journal.nombre(lignes.size(), "groupe") + ", dont "
                + lignes.stream().filter(a -> a.getSujet() != null).count() + " avec un sujet.";
    }

    /**
     * Sujets ouverts à la filière et pas encore attribués ailleurs, avec les places restantes de
     * chaque enseignant : sa capacité moins les projets que lui confient déjà les autres filières et ceux
     * repris d'une année passée, dans toutes les filières (US-80).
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
        projets.reprisParEncadrant(annee.getId())
                .forEach(e -> dejaConfies.merge((Long) e[0], (Long) e[1], Long::sum));
        Map<Long, Integer> places = new HashMap<>();
        capacites.forEach((id, capacite) -> places.put(id,
                (int) Math.max(0, capacite - dejaConfies.getOrDefault(id, 0L))));
        Map<Long, Long> encadrants = new HashMap<>();
        ouverts.stream().filter(s -> capacites.containsKey(s.getAuteur().getId()))
                .forEach(s -> encadrants.put(s.getId(), s.getAuteur().getId()));
        return new Offre(ouverts.stream().map(Sujet::getId).collect(Collectors.toSet()), encadrants, places);
    }

    /** Résultat de l'affectation de la filière, tel que la page du responsable l'affiche. */
    ResultatAffectation resultat(Filiere filiere, AnneeUniversitaire annee) {
        CalendrierVoeux calendrier = calendriers.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId())
                .orElse(null);
        List<ListeVoeux> candidates = listesNonVides(filiere.getId(), annee);
        Map<Long, ProfilEtudiant> etudiants = etudiants(filiere.getId(), annee);
        Map<Long, BigDecimal> notes = moyennes(annee, candidates);
        Map<Long, Integer> nbVoeux = candidates.stream()
                .collect(Collectors.toMap(l -> l.getGroupe().getId(), l -> l.getVoeux().size()));
        CampagneAffectation campagne = campagnes.findByFiliereIdAndAnneeId(filiere.getId(), annee.getId())
                .orElse(null);
        Lancement lancement = campagne == null ? null
                : new Lancement(nomComplet(campagne.getLanceePar()), campagne.getLanceeLe(), campagne.getGraine(),
                        campagne.getDureeMs());
        Publication publication = campagne == null || !campagne.estPubliee() ? null
                : new Publication(nomComplet(campagne.getPublieePar()), campagne.getPublieeLe());
        List<Affectation> obtenues = campagne == null ? List.of()
                : affectations.findByCampagneIdOrderByOrdre(campagne.getId());
        List<Sujet> libres = sujetsLibres(filiere, annee);
        Set<Long> auteurs = new HashSet<>();
        obtenues.stream().filter(a -> a.getSujet() != null).forEach(a -> auteurs.add(a.getSujet().getAuteur().getId()));
        libres.forEach(l -> auteurs.add(l.getAuteur().getId()));
        Map<Long, Integer> capacites = capacites(auteurs);
        Map<Long, Long> confies = encadrements(annee);
        List<LigneAffectation> lignes = obtenues.stream().map(a -> {
            Long encadrant = a.getSujet() == null ? null : a.getSujet().getAuteur().getId();
            boolean depassement = encadrant != null && capacites.containsKey(encadrant)
                    && confies.getOrDefault(encadrant, 0L) > capacites.get(encadrant);
            return new LigneAffectation(a.getOrdre(), a.getGroupe().getId(), membres(a.getGroupe(), etudiants),
                    a.getMoyenne(), sujet(a.getSujet()), a.getRangVoeu(),
                    nbVoeux.getOrDefault(a.getGroupe().getId(), 0), a.isManuel(), depassement, a.isSansVoeux());
        }).toList();
        List<SujetLibre> sujetsLibres = libres.stream().map(l -> {
            Long encadrant = l.getAuteur().getId();
            Integer places = capacites.containsKey(encadrant)
                    ? (int) Math.max(0, capacites.get(encadrant) - confies.getOrDefault(encadrant, 0L))
                    : null;
            return new SujetLibre(l.getId(), l.getTitre(), l.getNbEtudiants(), encadrant, nomComplet(l.getAuteur()),
                    l.getEntreprise(), places);
        }).toList();
        Set<Long> places = new HashSet<>();
        candidates.forEach(l -> l.getGroupe().getMembres().forEach(m -> places.add(m.getEtudiant().getId())));
        obtenues.forEach(a -> a.getGroupe().getMembres().forEach(m -> places.add(m.getEtudiant().getId())));
        Set<Long> repris = projets.etudiantsRepris(annee.getId()).stream().filter(r -> r[0].equals(filiere.getId()))
                .map(r -> (Long) r[1]).collect(Collectors.toSet());
        places.addAll(repris);
        // US-80 : leur projet attend d'être repris, sur la page « Projets repris ».
        List<AReprendre> aReprendre = aReprendre(filiere, annee, etudiants);
        aReprendre.forEach(a -> places.add(a.etudiantId()));
        return new ResultatAffectation(annee.getLibelle(), filiere.getId(), filiere.getCode(), filiere.getNom(),
                calendrier == null ? null : calendrier.getDateLimite(), CalendrierVoeuxService.clos(calendrier),
                candidates.size(), manquantes(candidates, notes, etudiants), lancement, publication, lignes,
                sansVoeux(filiere, annee, etudiants, places), campagne == null ? null : statistiques(lignes, etudiants, repris.size()),
                interdits.existsByFiliereIdAndAnneeId(filiere.getId(), annee.getId()), sujetsLibres, repris.size(),
                aReprendre);
    }

    private List<AReprendre> aReprendre(Filiere filiere, AnneeUniversitaire annee,
            Map<Long, ProfilEtudiant> etudiants) {
        Map<Long, Ancien> enAttente = anciens.de(List.of(filiere.getId()), annee).stream()
                .filter(Ancien::attendUneReprise).collect(Collectors.toMap(Ancien::etudiantId, Function.identity()));
        return etudiants.values().stream().filter(p -> enAttente.containsKey(p.getId())).sorted(ORDRE_ALPHABETIQUE)
                .map(p -> {
                    Ancien a = enAttente.get(p.getId());
                    return new AReprendre(p.getId(), List.of(etudiant(p)), a.titre(), a.annee());
                }).toList();
    }

    /**
     * Étudiants de la filière absents du résultat, faute de vœux, et qui n'ont pas de projet à reprendre ou
     * déjà repris : un binôme forme une seule entrée, désignée par son premier membre ; par ordre alphabétique.
     */
    private List<SansVoeux> sansVoeux(Filiere filiere, AnneeUniversitaire annee, Map<Long, ProfilEtudiant> etudiants,
            Set<Long> places) {
        Map<Long, Groupe> groupeDe = new HashMap<>();
        groupes.deLaFiliere(filiere.getId(), annee.getId())
                .forEach(g -> g.getMembres().forEach(m -> groupeDe.put(m.getEtudiant().getId(), g)));
        Set<Long> vus = new HashSet<>();
        List<SansVoeux> liste = new ArrayList<>();
        etudiants.values().stream().filter(p -> !places.contains(p.getId())).sorted(ORDRE_ALPHABETIQUE)
                .forEach(p -> {
                    if (!vus.add(p.getId())) {
                        return;
                    }
                    Groupe g = groupeDe.get(p.getId());
                    if (g == null) {
                        liste.add(new SansVoeux(p.getId(), List.of(etudiant(p))));
                        return;
                    }
                    g.getMembres().forEach(m -> vus.add(m.getEtudiant().getId()));
                    liste.add(new SansVoeux(p.getId(), membres(g, etudiants)));
                });
        return liste;
    }

    /** Statistiques d'une affectation lancée : rangs obtenus par les groupes ayant classé des sujets. */
    static Statistiques statistiques(List<LigneAffectation> lignes, Map<Long, ProfilEtudiant> etudiants,
            int repris) {
        int[] parRang = new int[RANGS];
        int horsVoeux = 0;
        int sansSujet = 0;
        int groupesAvecVoeux = 0;
        int affectes = repris;
        for (LigneAffectation l : lignes) {
            if (l.sujet() != null) {
                affectes += l.membres().size();
            }
            if (l.sansVoeux()) {
                continue;
            }
            groupesAvecVoeux++;
            if (l.sujet() == null) {
                sansSujet++;
            } else if (l.rangVoeu() == null) {
                horsVoeux++;
            } else {
                parRang[l.rangVoeu() - 1]++;
            }
        }
        return new Statistiques(groupesAvecVoeux, Arrays.stream(parRang).boxed().toList(), horsVoeux,
                sansSujet, pourcentage(parRang[0], groupesAvecVoeux), etudiants.size(), affectes);
    }

    /** Part en pourcentage entier, null quand il n'y a personne à compter. */
    static Integer pourcentage(long part, int total) {
        return total == 0 ? null : (int) Math.round(100.0 * part / total);
    }

    /** Sujets validés de la filière que personne n'a obtenus cette année, par titre. */
    List<Sujet> sujetsLibres(Filiere filiere, AnneeUniversitaire annee) {
        Set<Long> pris = new HashSet<>(affectations.sujetsPris(annee.getId()));
        return sujets.catalogue(annee.getId(), filiere.getId()).stream().filter(s -> !pris.contains(s.getId()))
                .sorted(Comparator.comparing((Sujet s) -> Textes.normaliser(s.getTitre()))).toList();
    }

    /** Capacité d'encadrement de ceux de ces auteurs qui sont enseignants ; les autres n'ont pas de limite. */
    public Map<Long, Integer> capacites(Collection<Long> auteurs) {
        if (auteurs.isEmpty()) {
            return Map.of();
        }
        return profilsEnseignants.findByIdIn(auteurs).stream()
                .collect(Collectors.toMap(ProfilEnseignant::getId, ProfilEnseignant::getCapaciteEncadrement));
    }

    /**
     * Projets confiés cette année à chaque encadrant, toutes filières : ceux de l'affectation, publiée ou
     * non, et les projets repris (US-80), qui n'y figurent jamais.
     */
    public Map<Long, Long> encadrements(AnneeUniversitaire annee) {
        Map<Long, Long> confies = new HashMap<>();
        affectations.encadrements(annee.getId()).forEach(e -> confies.put((Long) e[0], (Long) e[1]));
        projets.reprisParEncadrant(annee.getId()).forEach(e -> confies.merge((Long) e[0], (Long) e[1], Long::sum));
        return confies;
    }

    private List<ListeVoeux> listesNonVides(Long filiereId, AnneeUniversitaire annee) {
        return listes.deLaFiliere(filiereId, annee.getId()).stream().filter(l -> !l.getVoeux().isEmpty())
                .sorted(Comparator.comparing(l -> l.getGroupe().getId())).toList();
    }

    /** Les étudiants de la filière, sans ceux qui ont déjà soutenu (US-80). */
    Map<Long, ProfilEtudiant> etudiants(Long filiereId, AnneeUniversitaire annee) {
        Set<Long> retires = anciens.retires(filiereId, annee);
        return profilsEtudiants.findByFiliereId(filiereId).stream().filter(p -> !retires.contains(p.getId()))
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

    /** Moyenne du groupe pour cette année, null si l'un de ses membres n'en a pas. */
    BigDecimal moyenne(Groupe groupe, AnneeUniversitaire annee) {
        List<Long> membres = groupe.getMembres().stream().map(m -> m.getEtudiant().getId()).toList();
        Map<Long, BigDecimal> notes = moyennes.deLAnnee(annee.getId(), membres).stream()
                .collect(Collectors.toMap(MoyenneEtudiant::getEtudiantId, MoyenneEtudiant::getMoyenne));
        return notes.keySet().containsAll(membres) ? moyenne(groupe, notes) : null;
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
                : new SujetAffecte(s.getId(), s.getTitre(), s.getAuteur().getId(), nomComplet(s.getAuteur()),
                        s.getEntreprise());
    }

    public static String nomComplet(Utilisateur u) {
        return u.getPrenom() + " " + u.getNom();
    }

    AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> conflit("Aucune année universitaire n'est active."));
    }

    static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
