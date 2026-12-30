package td.insta.pfe.sujet;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.BinomeInterditRepository;
import td.insta.pfe.commun.Textes;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.sujet.SujetDtos.Catalogue;
import td.insta.pfe.sujet.SujetDtos.Facettes;
import td.insta.pfe.sujet.SujetDtos.FiliereCourte;
import td.insta.pfe.sujet.SujetDtos.FiltresCatalogue;
import td.insta.pfe.sujet.SujetDtos.PersonneCourte;
import td.insta.pfe.sujet.SujetDtos.SujetCatalogue;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Catalogue des sujets validés de l'année active (US-17, BF-04). Un étudiant n'y voit que les
 * sujets ouverts à sa filière ; enseignants, responsables et administrateur voient toutes les
 * filières. Les filtres s'appliquent aux sujets visibles, et les listes de filtres ne proposent que
 * des valeurs présentes parmi eux.
 */
@Service
@Transactional(readOnly = true)
public class CatalogueService {

    private final SujetRepository sujets;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;
    private final ProfilEtudiantRepository profilsEtudiants;
    private final BinomeInterditRepository binomesInterdits;
    private final ProjetRepository projets;

    public CatalogueService(SujetRepository sujets, AnneeUniversitaireRepository annees,
            UtilisateurRepository utilisateurs, ProfilEtudiantRepository profilsEtudiants,
            BinomeInterditRepository binomesInterdits, ProjetRepository projets) {
        this.sujets = sujets;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
        this.profilsEtudiants = profilsEtudiants;
        this.binomesInterdits = binomesInterdits;
        this.projets = projets;
    }

    public Catalogue consulter(FiltresCatalogue filtres, Long utilisateurId) {
        Filiere imposee = filiereImposee(utilisateurId);
        AnneeUniversitaire annee = annees.findByActiveTrue().orElse(null);
        if (annee == null) {
            return new Catalogue(null, imposee == null ? null : FiliereCourte.de(imposee), 0, List.of(),
                    new Facettes(List.of(), List.of(), List.of(), List.of()), imposee == null ? null : true);
        }
        List<Sujet> visibles = sujets.catalogue(annee.getId(), imposee == null ? null : imposee.getId());
        Long filiere = imposee == null ? filtres.filiere() : null;
        String texte = normaliser(filtres.texte());
        List<SujetCatalogue> retenus = visibles.stream()
                .filter(s -> filiere == null || s.getFilieres().stream().anyMatch(f -> f.getId().equals(filiere)))
                .filter(s -> vide(filtres.domaine()) || memeValeur(s.getDomaine(), filtres.domaine()))
                .filter(s -> vide(filtres.technologie()) || s.getTechnologies().stream()
                        .anyMatch(t -> memeValeur(t, filtres.technologie())))
                .filter(s -> filtres.encadrant() == null || s.getAuteur().getId().equals(filtres.encadrant()))
                .filter(s -> texte.isEmpty() || contient(s, texte))
                .sorted(Comparator.comparing((Sujet s) -> s.getTitre().toLowerCase(Locale.ROOT)))
                .map(SujetCatalogue::de)
                .toList();
        Boolean binomes = imposee == null ? null
                : !binomesInterdits.existsByFiliereIdAndAnneeId(imposee.getId(), annee.getId());
        return new Catalogue(annee.getLibelle(), imposee == null ? null : FiliereCourte.de(imposee),
                visibles.size(), retenus, facettes(visibles, imposee == null), binomes);
    }

    /**
     * Un sujet validé est lisible par le personnel enseignant et l'administrateur, et par les
     * étudiants des filières qu'il vise (US-17). Un sujet affecté, copie d'un projet repris (US-80), n'est
     * lisible, côté étudiants, que par ceux qui le réalisent.
     */
    boolean lisibleAuCatalogue(Sujet s, Long utilisateurId) {
        boolean affecte = s.getStatut() == StatutSujet.AFFECTE;
        if (s.getStatut() != StatutSujet.VALIDE && !affecte) {
            return false;
        }
        Utilisateur u = utilisateurs.findById(utilisateurId).orElse(null);
        if (u == null || !u.isActif()) {
            return false;
        }
        return switch (u.getRole()) {
            case ENSEIGNANT, RESPONSABLE, ADMINISTRATEUR -> true;
            case ETUDIANT -> affecte ? projets.realisePar(s.getId(), utilisateurId) : profilsEtudiants.findById(utilisateurId)
                    .map(p -> s.getFilieres().stream().anyMatch(f -> f.getId().equals(p.getFiliere().getId())))
                    .orElse(false);
            default -> false;
        };
    }

    /** La filière de l'étudiant connecté ; null pour le personnel, qui voit toutes les filières. */
    private Filiere filiereImposee(Long utilisateurId) {
        Utilisateur u = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (u.getRole() != Role.ETUDIANT) {
            return null;
        }
        return profilsEtudiants.findById(utilisateurId).map(p -> p.getFiliere())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Votre compte n'est rattaché à aucune filière : contactez la scolarité."));
    }

    private static Facettes facettes(List<Sujet> visibles, boolean avecFilieres) {
        List<FiliereCourte> filieres = avecFilieres
                ? uniques(visibles.stream().flatMap(s -> s.getFilieres().stream()).toList(), Filiere::getId)
                        .stream().sorted(Comparator.comparing(Filiere::getCode)).map(FiliereCourte::de).toList()
                : List.of();
        List<String> domaines = sansDoublons(visibles.stream().map(Sujet::getDomaine).toList());
        List<String> technologies = sansDoublons(visibles.stream().flatMap(s -> s.getTechnologies().stream()).toList());
        List<PersonneCourte> encadrants = uniques(visibles.stream().map(Sujet::getAuteur).toList(), Utilisateur::getId)
                .stream()
                .sorted(Comparator.comparing(Utilisateur::getNom).thenComparing(Utilisateur::getPrenom))
                .map(PersonneCourte::de)
                .toList();
        return new Facettes(filieres, domaines, technologies, encadrants);
    }

    private static <T> List<T> uniques(List<T> elements, Function<T, Long> cle) {
        return List.copyOf(elements.stream().collect(Collectors.toMap(cle, Function.identity(), (a, b) -> a))
                .values());
    }

    /**
     * Sans doublon de casse ni d'accent (« angular » rejoint « Angular »), triés sans en tenir
     * compte. Entre deux écritures, la même est toujours retenue, quel que soit l'ordre des sujets.
     */
    private static List<String> sansDoublons(List<String> valeurs) {
        Map<String, String> parCle = new TreeMap<>();
        for (String v : valeurs) {
            parCle.merge(normaliser(v), v, (a, b) -> a.compareTo(b) <= 0 ? a : b);
        }
        return List.copyOf(parCle.values());
    }

    private static boolean contient(Sujet s, String texte) {
        return normaliser(s.getTitre()).contains(texte) || normaliser(s.getDescription()).contains(texte)
                || normaliser(s.getObjectifs()).contains(texte) || normaliser(s.getDomaine()).contains(texte)
                || normaliser(s.getEntreprise()).contains(texte)
                || s.getTechnologies().stream().anyMatch(t -> normaliser(t).contains(texte));
    }

    private static boolean vide(String valeur) {
        return valeur == null || valeur.isBlank();
    }

    /** Minuscules, sans accents ni espaces en trop : « Énergie  Solaire » → « energie solaire ». */
    static String normaliser(String texte) {
        return Textes.normaliser(texte);
    }

    /** Égalité sans tenir compte de la casse, des accents ni des espaces en trop. */
    static boolean memeValeur(String a, String b) {
        return Objects.equals(normaliser(a), normaliser(b));
    }
}
