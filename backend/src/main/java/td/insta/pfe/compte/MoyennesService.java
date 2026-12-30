package td.insta.pfe.compte;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.commun.Textes;
import td.insta.pfe.compte.ImportDtos.ErreurLigne;
import td.insta.pfe.compte.LecteurCsv.CsvInvalide;
import td.insta.pfe.compte.LecteurCsv.Enregistrement;
import td.insta.pfe.compte.MoyennesDtos.MoyenneLue;
import td.insta.pfe.compte.MoyennesDtos.MoyenneVue;
import td.insta.pfe.compte.MoyennesDtos.Moyennes;
import td.insta.pfe.compte.MoyennesDtos.RapportMoyennes;
import td.insta.pfe.journal.ActionJournal;
import td.insta.pfe.journal.Journal;
import td.insta.pfe.projet.AnciensEtudiants;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Moyennes des étudiants pour l'année active (US-23), saisies une à une ou importées d'un CSV par
 * le responsable de la filière (l'administrateur pour toutes). Elles classent les groupes à
 * l'affectation. L'import est « tout ou rien », comme celui des étudiants.
 */
@Service
@Transactional
public class MoyennesService {

    static final long TAILLE_MAX = 1024L * 1024;
    static final int LIGNES_MAX = 2000;

    /** Colonnes attendues et les intitulés acceptés (comparés sans accents, espaces ni casse). */
    private static final Map<String, Set<String>> COLONNES = new LinkedHashMap<>();

    static {
        COLONNES.put("matricule", Set.of("matricule", "numeromatricule", "numerodematricule"));
        COLONNES.put("moyenne", Set.of("moyenne", "moyennegenerale", "moyenneannuelle", "moyennesur20"));
    }

    private final MoyenneEtudiantRepository moyennes;
    private final ProfilEtudiantRepository profils;
    private final AnciensEtudiants anciens;
    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;
    private final Journal journal;

    public MoyennesService(MoyenneEtudiantRepository moyennes, ProfilEtudiantRepository profils, AnciensEtudiants anciens,
            PerimetreFilieres perimetre, AnneeUniversitaireRepository annees, UtilisateurRepository utilisateurs,
            Journal journal) {
        this.moyennes = moyennes;
        this.profils = profils;
        this.anciens = anciens;
        this.perimetre = perimetre;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
        this.journal = journal;
    }

    @Transactional(readOnly = true)
    public Moyennes consulter(Long utilisateurId, Long filiereId) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        AnneeUniversitaire annee = anneeActive();
        List<ProfilEtudiant> etudiants = etudiants(filiereId, annee);
        Map<Long, MoyenneEtudiant> parEtudiant = parEtudiant(annee, etudiants);
        return new Moyennes(annee.getLibelle(), filiere.getId(), filiere.getCode(), filiere.getNom(),
                etudiants.stream().map(p -> vue(p, parEtudiant.get(p.getId()))).toList());
    }

    public MoyenneVue saisir(Long utilisateurId, Long filiereId, Long etudiantId, BigDecimal moyenne) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        AnneeUniversitaire annee = anneeActive();
        ProfilEtudiant profil = profils.findById(etudiantId).filter(p -> p.getFiliere().getId().equals(filiereId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Étudiant introuvable."));
        anciens.retireDepuis(profil, annee).ifPresent(a -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, dejaSoutenu(profil, a));
        });
        MoyenneEtudiant.Cle cle = new MoyenneEtudiant.Cle(etudiantId, annee.getId());
        if (moyenne == null) {
            moyennes.findById(cle).ifPresent(m -> {
                moyennes.delete(m);
                journaliser(ActionJournal.MOYENNE_EFFACEE, utilisateurId, annee, filiere, profil);
            });
            return vue(profil, null);
        }
        if (!MoyenneEtudiant.valide(moyenne)) {
            throw invalide("La moyenne doit être comprise entre 0 et 20, avec deux décimales au plus.");
        }
        Utilisateur auteur = auteur(utilisateurId);
        MoyenneEtudiant m = moyennes.findById(cle).orElse(null);
        if (m == null) {
            m = moyennes.save(new MoyenneEtudiant(etudiantId, annee.getId(), moyenne, auteur));
            journaliser(ActionJournal.MOYENNE_SAISIE, utilisateurId, annee, filiere, profil);
        } else {
            boolean autre = m.getMoyenne().compareTo(moyenne) != 0;
            m.changer(moyenne, auteur);
            if (autre) {
                journaliser(ActionJournal.MOYENNE_MODIFIEE, utilisateurId, annee, filiere, profil);
            }
        }
        return vue(profil, m);
    }

    /** Pourquoi ce matricule n'est pas dans la liste de l'année : inconnu, ou étudiant qui a déjà soutenu. */
    private String inconnu(String matricule, Filiere filiere, AnneeUniversitaire annee) {
        return profils.findByMatricule(matricule).filter(p -> p.getFiliere().getId().equals(filiere.getId()))
                .flatMap(p -> anciens.retireDepuis(p, annee).map(a -> dejaSoutenu(p, a)))
                .orElse("Aucun étudiant de " + filiere.getCode() + " n'a le matricule " + matricule + ".");
    }

    private static String dejaSoutenu(ProfilEtudiant p, String annee) {
        return nomComplet(p.getUtilisateur()) + " a déjà soutenu, en " + annee
                + " : réinscrivez cet étudiant sur la page « Projets repris » s'il refait un PFE cette année.";
    }

    private void journaliser(ActionJournal action, Long utilisateurId, AnneeUniversitaire annee, Filiere filiere,
            ProfilEtudiant profil) {
        moyennes.flush();
        journal.noter(action, utilisateurId, annee, filiere.getCode(), nomComplet(profil.getUtilisateur()), null);
    }

    /**
     * Vérifie le fichier puis, sauf en simulation, enregistre les moyennes s'il n'y a aucune erreur.
     * Les étudiants absents du fichier gardent leur moyenne.
     */
    public RapportMoyennes importer(Long utilisateurId, Long filiereId, byte[] fichier, boolean simulation) {
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        AnneeUniversitaire annee = anneeActive();
        List<Enregistrement> lignes = lire(fichier);
        Map<String, Integer> index = indexColonnes(lignes.getFirst());
        lignes = lignes.subList(1, lignes.size()).stream().filter(e -> !e.estVide()).toList();
        if (lignes.isEmpty()) {
            throw invalide("Le fichier ne contient aucune moyenne sous la ligne d'en-tête.");
        }
        if (lignes.size() > LIGNES_MAX) {
            throw invalide("Le fichier contient " + lignes.size() + " lignes ; la limite est de " + LIGNES_MAX
                    + " par import.");
        }
        List<ProfilEtudiant> etudiants = etudiants(filiereId, annee);
        Map<String, ProfilEtudiant> parMatricule = etudiants.stream()
                .collect(Collectors.toMap(ProfilEtudiant::getMatricule, Function.identity()));
        Map<Long, MoyenneEtudiant> existantes = parEtudiant(annee, etudiants);
        Map<String, Integer> vus = new HashMap<>();
        List<MoyenneLue> valides = new ArrayList<>();
        List<ErreurLigne> erreurs = new ArrayList<>();
        for (Enregistrement l : lignes) {
            String matricule = ProfilEtudiant.normaliserMatricule(l.champ(index.get("matricule")));
            String texte = l.champ(index.get("moyenne"));
            List<String> messages = new ArrayList<>();
            ProfilEtudiant p = parMatricule.get(matricule);
            if (matricule.isEmpty()) {
                messages.add("Matricule manquant.");
            } else if (p == null) {
                messages.add(inconnu(matricule, filiere, annee));
            } else if (vus.containsKey(matricule)) {
                messages.add("Matricule " + matricule + " déjà présent à la ligne " + vus.get(matricule) + ".");
            }
            vus.putIfAbsent(matricule, l.ligne());
            BigDecimal moyenne = lireMoyenne(texte);
            if (texte.isEmpty()) {
                messages.add("Moyenne manquante.");
            } else if (moyenne == null) {
                messages.add("Moyenne invalide : « " + texte + " » (un nombre entre 0 et 20, deux décimales au plus).");
            }
            if (messages.isEmpty()) {
                MoyenneEtudiant ancienne = existantes.get(p.getId());
                valides.add(new MoyenneLue(l.ligne(), matricule, nomComplet(p.getUtilisateur()), moyenne,
                        ancienne == null ? null : ancienne.getMoyenne()));
            } else {
                erreurs.add(new ErreurLigne(l.ligne(), p == null ? matricule : nomComplet(p.getUtilisateur()),
                        messages));
            }
        }
        if (simulation || !erreurs.isEmpty()) {
            return new RapportMoyennes(lignes.size(), false, valides, erreurs);
        }
        Utilisateur auteur = auteur(utilisateurId);
        int saisies = 0;
        int modifiees = 0;
        for (MoyenneLue v : valides) {
            ProfilEtudiant p = parMatricule.get(v.matricule());
            MoyenneEtudiant m = existantes.get(p.getId());
            if (m == null) {
                moyennes.save(new MoyenneEtudiant(p.getId(), annee.getId(), v.moyenne(), auteur));
                saisies++;
            } else {
                if (m.getMoyenne().compareTo(v.moyenne()) != 0) {
                    modifiees++;
                }
                m.changer(v.moyenne(), auteur);
            }
        }
        if (saisies + modifiees > 0) {
            moyennes.flush();
            // Une ligne par import, avec le nombre de changements, sans aucune moyenne (US-55).
            journal.noter(ActionJournal.MOYENNES_IMPORTEES, utilisateurId, annee, filiere.getCode(), filiere.getNom(),
                    "Moyennes saisies : " + saisies + ". Moyennes modifiées : " + modifiees + ".");
        }
        return new RapportMoyennes(lignes.size(), true, valides, List.of());
    }

    /** « 12,5 », « 12.50 » ou « 14 » ; null si ce n'est pas une moyenne sur 20 à deux décimales au plus. */
    static BigDecimal lireMoyenne(String texte) {
        String t = texte.strip().replace(',', '.');
        int points = 0;
        for (char c : t.toCharArray()) {
            if (c == '.') {
                points++;
            } else if (c < '0' || c > '9') {
                return null;
            }
        }
        if (t.isEmpty() || points > 1 || t.startsWith(".") || t.endsWith(".")) {
            return null;
        }
        BigDecimal m = new BigDecimal(t);
        return MoyenneEtudiant.valide(m) ? m.setScale(MoyenneEtudiant.DECIMALES) : null;
    }

    private static List<Enregistrement> lire(byte[] fichier) {
        if (fichier.length == 0) {
            throw invalide("Le fichier est vide.");
        }
        if (fichier.length > TAILLE_MAX) {
            throw invalide("Le fichier dépasse 1 Mo. Découpez-le en plusieurs fichiers.");
        }
        try {
            List<Enregistrement> lignes = LecteurCsv.lire(fichier);
            if (lignes.isEmpty()) {
                throw invalide("Le fichier est vide.");
            }
            return lignes;
        } catch (CsvInvalide e) {
            throw invalide(e.getMessage());
        }
    }

    private static Map<String, Integer> indexColonnes(Enregistrement entete) {
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < entete.champs().size(); i++) {
            String intitule = simplifier(entete.champ(i));
            int position = i;
            COLONNES.forEach((colonne, intitules) -> {
                if (intitules.contains(intitule)) {
                    index.putIfAbsent(colonne, position);
                }
            });
        }
        List<String> manquantes = COLONNES.keySet().stream().filter(c -> !index.containsKey(c)).toList();
        if (!manquantes.isEmpty()) {
            throw invalide("Colonne" + (manquantes.size() > 1 ? "s" : "") + " introuvable"
                    + (manquantes.size() > 1 ? "s" : "") + " : " + String.join(", ", manquantes)
                    + ". La première ligne doit contenir les intitulés : "
                    + String.join(" ; ", COLONNES.keySet()) + ".");
        }
        return index;
    }

    /** « Moyenne générale » → « moyennegenerale » : sans accents, espaces, ponctuation ni casse. */
    private static String simplifier(String intitule) {
        String decompose = Normalizer.normalize(intitule, Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(decompose.length());
        for (char c : decompose.toLowerCase(Locale.ROOT).toCharArray()) {
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Les étudiants de la filière, sans ceux qui ont déjà soutenu (US-80). */
    private List<ProfilEtudiant> etudiants(Long filiereId, AnneeUniversitaire annee) {
        Set<Long> retires = anciens.retires(filiereId, annee);
        return profils.findByFiliereId(filiereId).stream().filter(p -> !retires.contains(p.getId()))
                .sorted(Comparator.comparing((ProfilEtudiant p) -> Textes.normaliser(p.getUtilisateur().getNom()))
                        .thenComparing(p -> Textes.normaliser(p.getUtilisateur().getPrenom()))
                        .thenComparing(ProfilEtudiant::getMatricule))
                .toList();
    }

    private Map<Long, MoyenneEtudiant> parEtudiant(AnneeUniversitaire annee, List<ProfilEtudiant> etudiants) {
        if (etudiants.isEmpty()) {
            return Map.of();
        }
        return moyennes.deLAnnee(annee.getId(), etudiants.stream().map(ProfilEtudiant::getId).toList()).stream()
                .collect(Collectors.toMap(MoyenneEtudiant::getEtudiantId, Function.identity()));
    }

    private static MoyenneVue vue(ProfilEtudiant p, MoyenneEtudiant m) {
        Utilisateur u = p.getUtilisateur();
        return new MoyenneVue(p.getId(), p.getMatricule(), u.getNom(), u.getPrenom(),
                m == null ? null : m.getMoyenne(), m == null ? null : nomComplet(m.getSaisiePar()),
                m == null ? null : m.getSaisieLe());
    }

    private static String nomComplet(Utilisateur u) {
        return u.getPrenom() + " " + u.getNom();
    }

    private Utilisateur auteur(Long utilisateurId) {
        return utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                "Aucune année universitaire n'est active."));
    }

    private static ResponseStatusException invalide(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
