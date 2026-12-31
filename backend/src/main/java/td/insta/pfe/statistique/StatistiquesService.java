package td.insta.pfe.statistique;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.compte.ProfilEnseignant;
import td.insta.pfe.compte.ProfilEnseignantRepository;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.projet.AnciensEtudiants;
import td.insta.pfe.projet.AnciensEtudiants.Ancien;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.statistique.StatistiquesDtos.Charge;
import td.insta.pfe.statistique.StatistiquesDtos.Domaine;
import td.insta.pfe.statistique.StatistiquesDtos.EtatSujets;
import td.insta.pfe.statistique.StatistiquesDtos.Statistiques;
import td.insta.pfe.statistique.StatistiquesDtos.StatistiquesFiliere;
import td.insta.pfe.statistique.StatistiquesDtos.TauxAffectation;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.sujet.StatutSujet;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.voeu.ListeVoeuxRepository;

/**
 * Tableau de bord statistique de l'année active (US-36), pour le responsable de chaque filière et
 * l'administrateur : taux d'affectation, état des sujets, offre et demande par domaine, charge des
 * encadrants. Un sujet qui vise plusieurs filières compte dans chacune.
 */
@Service
@Transactional(readOnly = true)
public class StatistiquesService {

    private static final Set<StatutSujet> OFFRE = Set.of(StatutSujet.VALIDE, StatutSujet.AFFECTE,
            StatutSujet.NON_RETENU);

    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final ProfilEtudiantRepository etudiants;
    private final ProfilEnseignantRepository enseignants;
    private final ProjetRepository projets;
    private final SujetRepository sujets;
    private final ListeVoeuxRepository listes;
    private final AnciensEtudiants anciens;

    public StatistiquesService(PerimetreFilieres perimetre, AnneeUniversitaireRepository annees,
            ProfilEtudiantRepository etudiants, ProfilEnseignantRepository enseignants, ProjetRepository projets,
            SujetRepository sujets, ListeVoeuxRepository listes, AnciensEtudiants anciens) {
        this.perimetre = perimetre;
        this.annees = annees;
        this.etudiants = etudiants;
        this.enseignants = enseignants;
        this.projets = projets;
        this.sujets = sujets;
        this.listes = listes;
        this.anciens = anciens;
    }

    public Statistiques statistiques(Long utilisateurId) {
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(
                HttpStatus.CONFLICT, "Aucune année universitaire n'est active."));
        List<Filiere> filieres = perimetre.de(utilisateurId);
        if (filieres.isEmpty()) {
            return new Statistiques(annee.getLibelle(), List.of());
        }
        List<Long> ids = filieres.stream().map(Filiere::getId).toList();
        Map<Long, Long> effectifs = new HashMap<>();
        etudiants.effectifs().forEach(e -> effectifs.put((Long) e[0], (Long) e[1]));
        // US-80 : ceux qui ont déjà soutenu ne sont plus à affecter.
        anciens.de(ids, annee).stream().filter(Ancien::estRetire)
                .forEach(a -> effectifs.merge(a.filiereId(), -1L, Long::sum));
        Map<Long, List<Projet>> projetsParFiliere = projets.desFilieres(ids, annee.getId()).stream()
                .collect(Collectors.groupingBy(p -> p.getGroupe().getFiliere().getId()));
        List<Sujet> proposes = sujets.deFilieres(annee.getId(), ids);
        Map<Long, List<Object[]>> voeux = listes.voeuxParDomaine(annee.getId(), ids).stream()
                .collect(Collectors.groupingBy(v -> (Long) v[0]));
        Map<Long, Long> suivis = new HashMap<>();
        projets.parEncadrant(annee.getId()).forEach(e -> suivis.put((Long) e[0], (Long) e[1]));
        Set<Long> encadrants = projetsParFiliere.values().stream().flatMap(List::stream)
                .map(p -> p.getEncadrant().getId()).collect(Collectors.toSet());
        Map<Long, Integer> capacites = encadrants.isEmpty() ? Map.of()
                : enseignants.findByIdIn(encadrants).stream()
                        .collect(Collectors.toMap(ProfilEnseignant::getId, ProfilEnseignant::getCapaciteEncadrement));

        return new Statistiques(annee.getLibelle(), filieres.stream().map(f -> {
            List<Projet> siens = projetsParFiliere.getOrDefault(f.getId(), List.of());
            List<Sujet> offerts = proposes.stream()
                    .filter(s -> s.getFilieres().stream().anyMatch(x -> x.getId().equals(f.getId()))).toList();
            return new StatistiquesFiliere(f.getId(), f.getCode(), f.getNom(),
                    affectation(effectifs.getOrDefault(f.getId(), 0L).intValue(), siens), etatSujets(offerts, siens),
                    domaines(offerts, voeux.getOrDefault(f.getId(), List.of())),
                    charges(siens, suivis, capacites));
        }).toList());
    }

    static TauxAffectation affectation(int inscrits, List<Projet> siens) {
        int affectes = siens.stream().mapToInt(p -> p.getGroupe().getMembres().size()).sum();
        return new TauxAffectation(inscrits, affectes, pourcentage(affectes, inscrits), siens.size());
    }

    static EtatSujets etatSujets(List<Sujet> offerts, List<Projet> siens) {
        Set<Long> retenus = siens.stream().map(p -> p.getSujet().getId()).collect(Collectors.toSet());
        int soumis = 0;
        int valides = 0;
        int refuses = 0;
        int pourvus = 0;
        for (Sujet s : offerts) {
            if (s.getStatut() == StatutSujet.SOUMIS) {
                soumis++;
            } else if (s.getStatut() == StatutSujet.REFUSE) {
                refuses++;
            } else if (OFFRE.contains(s.getStatut())) {
                valides++;
                if (retenus.contains(s.getId())) {
                    pourvus++;
                }
            }
        }
        return new EtatSujets(soumis, valides, refuses, pourvus);
    }

    /**
     * Domaines de l'offre et de la demande, regroupés sans tenir compte de la casse ni des espaces
     * autour ; les plus demandés d'abord, puis les plus offerts, puis par nom.
     */
    static List<Domaine> domaines(List<Sujet> offerts, List<Object[]> voeux) {
        Map<String, String> noms = new LinkedHashMap<>();
        Map<String, int[]> compteurs = new HashMap<>();
        // Par ordre de création : l'orthographe retenue pour un domaine est celle du premier sujet.
        for (Sujet s : offerts.stream().sorted(Comparator.comparing(Sujet::getId)).toList()) {
            if (OFFRE.contains(s.getStatut())) {
                compteur(s.getDomaine(), noms, compteurs)[0]++;
            }
        }
        for (Object[] v : voeux) {
            int[] c = compteur((String) v[1], noms, compteurs);
            c[1]++;
            if (((Number) v[2]).intValue() == 1) {
                c[2]++;
            }
        }
        return noms.entrySet().stream().map(e -> {
            int[] c = compteurs.get(e.getKey());
            return new Domaine(e.getValue(), c[0], c[1], c[2]);
        }).sorted(Comparator.comparingInt(Domaine::voeux).reversed().thenComparing(
                Comparator.comparingInt(Domaine::sujets).reversed()).thenComparing(Domaine::nom,
                        String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private static int[] compteur(String domaine, Map<String, String> noms, Map<String, int[]> compteurs) {
        String nom = domaine.trim();
        String cle = nom.toLowerCase(Locale.ROOT);
        noms.putIfAbsent(cle, nom);
        return compteurs.computeIfAbsent(cle, k -> new int[3]);
    }

    /** Encadrants des projets de la filière : en dépassement d'abord, puis les plus chargés, puis par nom. */
    static List<Charge> charges(List<Projet> siens, Map<Long, Long> suivis, Map<Long, Integer> capacites) {
        Map<Long, Utilisateur> encadrants = new LinkedHashMap<>();
        Map<Long, Integer> dansFiliere = new HashMap<>();
        for (Projet p : siens) {
            Utilisateur e = p.getEncadrant();
            encadrants.putIfAbsent(e.getId(), e);
            dansFiliere.merge(e.getId(), 1, Integer::sum);
        }
        List<Charge> charges = new ArrayList<>();
        for (Utilisateur e : encadrants.values()) {
            int total = suivis.getOrDefault(e.getId(), 0L).intValue();
            Integer capacite = capacites.get(e.getId());
            charges.add(new Charge(e.getId(), e.getPrenom() + " " + e.getNom(), e.getRole() == Role.ENCADRANT_EXTERNE,
                    dansFiliere.get(e.getId()), total, capacite, capacite != null && total > capacite));
        }
        charges.sort(Comparator.comparing((Charge c) -> !c.depassement())
                .thenComparing(Comparator.comparingInt(Charge::projets).reversed())
                .thenComparing(Charge::nom, String.CASE_INSENSITIVE_ORDER));
        return charges;
    }

    /** Part en pourcentage entier, null quand il n'y a personne à compter. */
    static Integer pourcentage(int part, int total) {
        return total == 0 ? null : (int) Math.round(100.0 * part / total);
    }
}
