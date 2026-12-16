package td.insta.pfe.compte;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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

import jakarta.validation.Validator;
import td.insta.pfe.compte.CompteDtos.DemandeCompte;
import td.insta.pfe.compte.ImportDtos.ErreurLigne;
import td.insta.pfe.compte.ImportDtos.EtudiantLu;
import td.insta.pfe.compte.ImportDtos.RapportImport;
import td.insta.pfe.compte.LecteurCsv.CsvInvalide;
import td.insta.pfe.compte.LecteurCsv.Enregistrement;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.FiliereRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Import des étudiants depuis un fichier CSV (US-12, BF-26).
 *
 * <p>L'import est « tout ou rien » : le fichier est d'abord entièrement vérifié, et les
 * comptes ne sont créés que si aucune ligne n'est en erreur. On évite ainsi les imports à
 * moitié faits, et le fichier corrigé peut être renvoyé tel quel. Chaque étudiant créé reçoit
 * l'e-mail d'activation (US-09).
 */
@Service
@Transactional
public class ImportEtudiantsService {

    static final long TAILLE_MAX = 1024L * 1024;
    static final int LIGNES_MAX = 2000;

    /** Colonnes attendues et les intitulés acceptés (comparés sans accents ni casse). */
    private static final Map<String, Set<String>> COLONNES = new LinkedHashMap<>();

    static {
        COLONNES.put("nom", Set.of("nom", "nomdefamille"));
        COLONNES.put("prenom", Set.of("prenom", "prenoms"));
        COLONNES.put("email", Set.of("email", "mail", "courriel", "adresseemail", "adressemail", "emailinstitutionnel"));
        COLONNES.put("matricule", Set.of("matricule", "numeromatricule", "numerodematricule"));
        COLONNES.put("filiere", Set.of("filiere", "codefiliere", "codedelafiliere"));
    }

    private final CompteService comptes;
    private final UtilisateurRepository utilisateurs;
    private final ProfilEtudiantRepository profilsEtudiants;
    private final FiliereRepository filieres;
    private final Validator validateur;

    public ImportEtudiantsService(CompteService comptes, UtilisateurRepository utilisateurs,
            ProfilEtudiantRepository profilsEtudiants, FiliereRepository filieres, Validator validateur) {
        this.comptes = comptes;
        this.utilisateurs = utilisateurs;
        this.profilsEtudiants = profilsEtudiants;
        this.filieres = filieres;
        this.validateur = validateur;
    }

    /**
     * Vérifie le fichier puis, sauf en simulation, crée les comptes s'il n'y a aucune erreur.
     * Le rapport est le même dans les deux cas ; seul {@code importe} change.
     */
    public RapportImport importer(byte[] fichier, boolean simulation) {
        RapportImport rapport = analyser(fichier);
        if (simulation || !rapport.erreurs().isEmpty()) {
            return rapport;
        }
        for (EtudiantLu e : rapport.etudiants()) {
            // creer() refait les contrôles : si un autre administrateur a pris une adresse entre
            // l'analyse et ici, l'exception annule tout l'import.
            comptes.creer(new DemandeCompte(e.nom(), e.prenom(), e.email(), Role.ETUDIANT, e.matricule(),
                    e.filiereId(), null, null, null, null, null));
        }
        return new RapportImport(rapport.lignes(), true, rapport.etudiants(), List.of());
    }

    private RapportImport analyser(byte[] fichier) {
        if (fichier.length == 0) {
            throw invalide("Le fichier est vide.");
        }
        if (fichier.length > TAILLE_MAX) {
            throw invalide("Le fichier dépasse 1 Mo. Découpez-le en plusieurs fichiers.");
        }
        List<Enregistrement> enregistrements;
        try {
            enregistrements = LecteurCsv.lire(fichier);
        } catch (CsvInvalide e) {
            throw invalide(e.getMessage());
        }
        if (enregistrements.isEmpty()) {
            throw invalide("Le fichier est vide.");
        }
        Map<String, Integer> index = indexColonnes(enregistrements.getFirst());
        List<Enregistrement> lignes = enregistrements.subList(1, enregistrements.size()).stream()
                .filter(e -> !e.estVide()).toList();
        if (lignes.isEmpty()) {
            throw invalide("Le fichier ne contient aucun étudiant sous la ligne d'en-tête.");
        }
        if (lignes.size() > LIGNES_MAX) {
            throw invalide("Le fichier contient " + lignes.size() + " étudiants ; la limite est de "
                    + LIGNES_MAX + " par import.");
        }
        return verifier(lignes, index);
    }

    /** Position de chaque colonne attendue dans l'en-tête ; les colonnes en plus sont ignorées. */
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

    private RapportImport verifier(List<Enregistrement> lignes, Map<String, Integer> index) {
        Map<String, Filiere> filieresActives = filieres.findAll().stream().filter(Filiere::isActif)
                .collect(Collectors.toMap(Filiere::getCode, Function.identity()));

        // Une seule requête pour toutes les adresses et une pour tous les matricules.
        Set<String> emailsPris = new HashSet<>(utilisateurs.emailsExistants(lignes.stream()
                .map(l -> Utilisateur.normaliserEmail(l.champ(index.get("email")))).toList()));
        Set<String> matriculesPris = new HashSet<>(profilsEtudiants.matriculesExistants(lignes.stream()
                .map(l -> ProfilEtudiant.normaliserMatricule(l.champ(index.get("matricule")))).toList()));

        Map<String, Integer> emailsVus = new HashMap<>();
        Map<String, Integer> matriculesVus = new HashMap<>();
        List<EtudiantLu> valides = new ArrayList<>();
        List<ErreurLigne> erreurs = new ArrayList<>();

        for (Enregistrement l : lignes) {
            String nom = l.champ(index.get("nom"));
            String prenom = l.champ(index.get("prenom"));
            String email = Utilisateur.normaliserEmail(l.champ(index.get("email")));
            String matricule = ProfilEtudiant.normaliserMatricule(l.champ(index.get("matricule")));
            String code = l.champ(index.get("filiere")).toUpperCase(Locale.ROOT);
            List<String> messages = new ArrayList<>();

            texte(messages, nom, "nom", 100);
            texte(messages, prenom, "prénom", 100);
            if (email.isEmpty()) {
                messages.add("E-mail manquant.");
            } else if (email.length() > 255 || !validateur.validateValue(DemandeCompte.class, "email", email).isEmpty()) {
                messages.add("E-mail invalide : « " + email + " ».");
            } else if (emailsPris.contains(email)) {
                messages.add("Un compte utilise déjà l'adresse " + email + ".");
            } else if (emailsVus.containsKey(email)) {
                messages.add("Adresse " + email + " déjà présente à la ligne " + emailsVus.get(email) + ".");
            }
            emailsVus.putIfAbsent(email, l.ligne());

            if (matricule.isEmpty()) {
                messages.add("Matricule manquant.");
            } else if (matricule.length() > 30) {
                messages.add("Matricule trop long (30 caractères au maximum).");
            } else if (matriculesPris.contains(matricule)) {
                messages.add("Le matricule " + matricule + " est déjà attribué.");
            } else if (matriculesVus.containsKey(matricule)) {
                messages.add("Matricule " + matricule + " déjà présent à la ligne " + matriculesVus.get(matricule) + ".");
            }
            matriculesVus.putIfAbsent(matricule, l.ligne());

            Filiere filiere = filieresActives.get(code);
            if (code.isEmpty()) {
                messages.add("Code de filière manquant.");
            } else if (filiere == null) {
                messages.add("Aucune filière active n'a le code « " + code + " ».");
            }

            if (messages.isEmpty()) {
                valides.add(new EtudiantLu(l.ligne(), nom, prenom, email, matricule, filiere.getId(), code,
                        filiere.getNom()));
            } else {
                erreurs.add(new ErreurLigne(l.ligne(), identite(prenom, nom, email), messages));
            }
        }
        return new RapportImport(lignes.size(), false, valides, erreurs);
    }

    private static void texte(List<String> messages, String valeur, String libelle, int max) {
        if (valeur.isEmpty()) {
            messages.add(Character.toUpperCase(libelle.charAt(0)) + libelle.substring(1) + " manquant.");
        } else if (valeur.length() > max) {
            messages.add("Le " + libelle + " dépasse " + max + " caractères.");
        }
    }

    private static String identite(String prenom, String nom, String email) {
        String complet = (prenom + " " + nom).strip();
        return complet.isEmpty() ? email : complet;
    }

    /** « Prénom(s) », « E-mail » → « prenoms », « email » : sans accents, espaces ni casse. */
    private static String simplifier(String intitule) {
        return Normalizer.normalize(intitule, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
    }

    private static ResponseStatusException invalide(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
