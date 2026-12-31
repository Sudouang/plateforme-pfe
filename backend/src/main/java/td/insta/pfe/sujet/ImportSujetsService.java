package td.insta.pfe.sujet;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.annotation.JsonIgnore;

import td.insta.pfe.compte.ImportDtos.ErreurLigne;
import td.insta.pfe.journal.ActionJournal;
import td.insta.pfe.journal.Journal;
import td.insta.pfe.similarite.TexteSujet;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.sujet.PerimetreResponsable.Perimetre;
import td.insta.pfe.sujet.SujetService.SujetDecide;
import td.insta.pfe.sujet.SujetsProchesDtos.LigneComparee;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Import de sujets depuis un classeur Excel par le responsable de filière (US-18, BF-05).
 *
 * <p>Comme l'import des étudiants, il est « tout ou rien » : tout le fichier est vérifié, et rien
 * n'est créé tant qu'une ligne est en erreur. Chaque sujet a pour auteur l'encadrant désigné par
 * son e-mail, et entre directement validé par le responsable qui importe, dans ses seules
 * filières. L'encadrant en est prévenu par e-mail, comme pour une validation ordinaire, et le journal
 * garde une ligne par sujet : on retrouve toujours qui a validé un sujet (US-55).
 */
@Service
@Transactional
public class ImportSujetsService {

    static final long TAILLE_MAX = 2L * 1024 * 1024;
    static final int LIGNES_MAX = 500;

    private final SujetRepository sujets;
    private final SujetService sujetService;
    private final UtilisateurRepository utilisateurs;
    private final PerimetreResponsable perimetres;
    private final ApplicationEventPublisher evenements;
    private final Journal journal;

    public ImportSujetsService(SujetRepository sujets, SujetService sujetService, UtilisateurRepository utilisateurs,
            PerimetreResponsable perimetres, ApplicationEventPublisher evenements, Journal journal) {
        this.sujets = sujets;
        this.sujetService = sujetService;
        this.utilisateurs = utilisateurs;
        this.perimetres = perimetres;
        this.evenements = evenements;
        this.journal = journal;
    }

    /**
     * @param lignes  nombre de sujets lus (en-tête et lignes vides exclus)
     * @param importe vrai si les sujets ont été créés ; jamais quand il reste une erreur
     * @param sujets  lignes valides, pour l'aperçu
     * @param erreurs lignes refusées et leurs motifs
     * @param comparaison dans l'aperçu, les lignes qui ont des sujets à comparer (US-57) ; {@code null} si la
     *                comparaison n'a pas été faite
     */
    public record RapportImportSujets(int lignes, boolean importe, List<SujetLu> sujets, List<ErreurLigne> erreurs,
            List<LigneComparee> comparaison) {

        RapportImportSujets avec(List<LigneComparee> comparaison) {
            return new RapportImportSujets(lignes, importe, sujets, erreurs, comparaison);
        }
    }

    public record SujetLu(int ligne, String titre, String encadrant, String domaine, int nbEtudiants,
            List<String> filieres, List<String> technologies, @JsonIgnore TexteSujet texte) {
    }

    /** Une ligne non vide du classeur et son numéro dans Excel (l'en-tête est la ligne 1). */
    private record LigneLue(int numero, Map<ColonneSujet, String> valeurs) {
        String get(ColonneSujet colonne) {
            return valeurs.get(colonne);
        }
    }

    /** Une ligne vérifiée, prête à devenir un sujet. */
    private record LigneValide(SujetLu lu, Utilisateur auteur, Sujet.Contenu contenu) {
    }

    public RapportImportSujets importer(byte[] fichier, boolean simulation, Long responsableId) {
        Perimetre p = perimetres.de(responsableId);
        List<LigneLue> lignes = lire(fichier);
        List<LigneValide> valides = new ArrayList<>();
        List<ErreurLigne> erreurs = new ArrayList<>();
        verifier(lignes, p, valides, erreurs);
        List<SujetLu> apercu = valides.stream().map(LigneValide::lu).toList();
        if (simulation || !erreurs.isEmpty()) {
            return new RapportImportSujets(lignes.size(), false, apercu, erreurs, null);
        }
        Utilisateur responsable = utilisateurs.findById(responsableId).orElseThrow();
        List<Sujet> importes = new ArrayList<>();
        for (LigneValide v : valides) {
            Sujet s = new Sujet(v.auteur(), p.annee(), v.contenu());
            s.soumettre();
            s.valider(responsable);
            importes.add(sujets.save(s));
            evenements.publishEvent(new SujetDecide(s.getId(), s.getTitre(), v.auteur().getEmail(),
                    v.auteur().getPrenom(), true, null));
        }
        // Le journal en dernier, une fois tous les sujets écrits. L'e-mail de l'encadrant n'y entre pas.
        sujets.flush();
        importes.forEach(s -> journal.noter(ActionJournal.SUJET_VALIDE, responsableId, p.annee(),
                SujetService.codesFilieres(s), s.getTitre(), "Import Excel."));
        return new RapportImportSujets(lignes.size(), true, apercu, List.of(), null);
    }

    // ---------- Lecture du classeur ----------

    /** Chaque ligne non vide de la première feuille, indexée par colonne. */
    private static List<LigneLue> lire(byte[] fichier) {
        if (fichier.length == 0) {
            throw invalide("Le fichier est vide.");
        }
        if (fichier.length > TAILLE_MAX) {
            throw invalide("Le fichier dépasse 2 Mo. Découpez-le en plusieurs fichiers.");
        }
        try (Workbook classeur = WorkbookFactory.create(new ByteArrayInputStream(fichier))) {
            Sheet feuille = classeur.getSheetAt(0);
            DataFormatter format = new DataFormatter(Locale.FRANCE);
            // Une formule n'est jamais recalculée : on lit la valeur enregistrée par Excel.
            format.setUseCachedValuesForFormulaCells(true);
            Row entete = feuille.getRow(feuille.getFirstRowNum());
            if (entete == null) {
                throw invalide("Le fichier est vide.");
            }
            Map<ColonneSujet, Integer> index = indexColonnes(entete, format);
            List<LigneLue> lignes = new ArrayList<>();
            for (int r = entete.getRowNum() + 1; r <= feuille.getLastRowNum(); r++) {
                Map<ColonneSujet, String> valeurs = valeurs(feuille.getRow(r), index, format);
                if (valeurs.values().stream().anyMatch(v -> !v.isBlank())) {
                    lignes.add(new LigneLue(r + 1, valeurs));
                }
                if (lignes.size() > LIGNES_MAX) {
                    throw invalide("Le fichier contient plus de " + LIGNES_MAX + " sujets : découpez-le.");
                }
            }
            if (lignes.isEmpty()) {
                throw invalide("Le fichier ne contient aucun sujet sous la ligne d'en-tête.");
            }
            return lignes;
        } catch (IOException | RuntimeException e) {
            if (e instanceof ResponseStatusException r) {
                throw r;
            }
            throw invalide("Ce fichier n'est pas un classeur Excel lisible (.xlsx). "
                    + "Partez du modèle à télécharger sur la page d'import.");
        }
    }

    private static Map<ColonneSujet, Integer> indexColonnes(Row entete, DataFormatter format) {
        Map<ColonneSujet, Integer> index = new EnumMap<>(ColonneSujet.class);
        for (Cell cell : entete) {
            String intitule = format.formatCellValue(cell);
            for (ColonneSujet col : ColonneSujet.values()) {
                if (col.reconnait(intitule)) {
                    index.putIfAbsent(col, cell.getColumnIndex());
                }
            }
        }
        List<String> manquantes = new ArrayList<>();
        for (ColonneSujet col : ColonneSujet.values()) {
            if (col.obligatoire && !index.containsKey(col)) {
                manquantes.add("« " + col.intitule + " »");
            }
        }
        if (!manquantes.isEmpty()) {
            throw invalide((manquantes.size() > 1 ? "Colonnes introuvables : " : "Colonne introuvable : ")
                    + String.join(", ", manquantes) + ". La première ligne doit porter les intitulés du modèle.");
        }
        return index;
    }

    private static Map<ColonneSujet, String> valeurs(Row ligne, Map<ColonneSujet, Integer> index,
            DataFormatter format) {
        Map<ColonneSujet, String> valeurs = new EnumMap<>(ColonneSujet.class);
        for (ColonneSujet col : ColonneSujet.values()) {
            Integer position = index.get(col);
            Cell cell = ligne == null || position == null ? null : ligne.getCell(position);
            valeurs.put(col, cell == null ? "" : format.formatCellValue(cell).strip());
        }
        return valeurs;
    }

    // ---------- Vérification ----------

    private void verifier(List<LigneLue> lignes, Perimetre p, List<LigneValide> valides,
            List<ErreurLigne> erreurs) {
        Map<String, Filiere> siennes = new HashMap<>();
        p.filieres().forEach(f -> siennes.put(f.getCode().toUpperCase(Locale.ROOT), f));
        Map<String, Utilisateur> encadrants = new HashMap<>();
        Map<Long, Set<String>> titresPris = new HashMap<>();
        Map<String, Integer> vus = new HashMap<>();

        for (LigneLue l : lignes) {
            int numero = l.numero();
            List<String> messages = new ArrayList<>();
            String titre = SujetService.espaces(l.get(ColonneSujet.TITRE));

            longueur(messages, titre, "Le titre", 200, true);
            longueur(messages, l.get(ColonneSujet.DESCRIPTION), "La description", 5000, true);
            longueur(messages, l.get(ColonneSujet.OBJECTIFS), "Les objectifs", 3000, true);
            longueur(messages, l.get(ColonneSujet.PREREQUIS), "Les prérequis", 2000, false);
            longueur(messages, l.get(ColonneSujet.DOMAINE), "Le domaine", 100, true);
            Integer nb = nbEtudiants(l.get(ColonneSujet.ETUDIANTS), messages);
            List<Filiere> visees = filieres(l.get(ColonneSujet.FILIERES), siennes, messages);
            List<String> technologies = SujetService.technologies(morceaux(l.get(ColonneSujet.TECHNOLOGIES)));
            if (technologies.size() > SujetDtos.MAX_TECHNOLOGIES) {
                messages.add("Pas plus de " + SujetDtos.MAX_TECHNOLOGIES + " technologies.");
            }
            technologies.stream().filter(t -> t.length() > 40).findFirst()
                    .ifPresent(t -> messages.add("La technologie « " + t + " » dépasse 40 caractères."));

            String email = Utilisateur.normaliserEmail(l.get(ColonneSujet.ENCADRANT));
            Utilisateur auteur = null;
            if (email.isEmpty()) {
                messages.add("E-mail de l'encadrant manquant.");
            } else {
                auteur = encadrants.computeIfAbsent(email, e -> utilisateurs.findByEmail(e).orElse(null));
                if (auteur == null || !auteur.isActif()
                        || (auteur.getRole() != Role.ENSEIGNANT && auteur.getRole() != Role.RESPONSABLE)) {
                    messages.add("Aucun enseignant actif n'a l'adresse " + email + ".");
                    auteur = null;
                }
            }

            if (auteur != null && !titre.isEmpty()) {
                Long auteurId = auteur.getId();
                Set<String> pris = titresPris.computeIfAbsent(auteurId,
                        id -> new HashSet<>(sujets.titresDe(p.annee().getId(), id)));
                String cle = auteurId + "|" + titre.toLowerCase(Locale.ROOT);
                if (pris.contains(titre.toLowerCase(Locale.ROOT))) {
                    messages.add("Ce sujet existe déjà pour " + auteur.getPrenom() + " " + auteur.getNom()
                            + " cette année.");
                } else if (vus.containsKey(cle)) {
                    messages.add("Même sujet et même encadrant qu'à la ligne " + vus.get(cle) + ".");
                }
                vus.putIfAbsent(cle, numero);
            }

            if (messages.isEmpty()) {
                String prerequis = l.get(ColonneSujet.PREREQUIS);
                Sujet.Contenu contenu = new Sujet.Contenu(titre, l.get(ColonneSujet.DESCRIPTION),
                        l.get(ColonneSujet.OBJECTIFS), prerequis.isEmpty() ? null : prerequis,
                        sujetService.domaine(l.get(ColonneSujet.DOMAINE)), nb, visees, technologies);
                SujetLu lu = new SujetLu(numero, titre, auteur.getPrenom() + " " + auteur.getNom(),
                        contenu.domaine(), nb, visees.stream().map(Filiere::getCode).toList(), technologies,
                        SujetsProchesService.texte(numero, contenu));
                valides.add(new LigneValide(lu, auteur, contenu));
            } else {
                erreurs.add(new ErreurLigne(numero, titre.isEmpty() ? "Sans titre" : titre, messages));
            }
        }
    }

    private static void longueur(List<String> messages, String valeur, String libelle, int max, boolean requis) {
        if (requis && valeur.isBlank()) {
            messages.add(libelle + (libelle.startsWith("Les") ? " manquent." : " manque."));
        } else if (valeur.length() > max) {
            messages.add(libelle + " dépasse" + (libelle.startsWith("Les") ? "nt " : " ") + max + " caractères.");
        }
    }

    /** « 1 », « 2 », « 2,0 » (cellule numérique) ou « binôme » / « seul ». */
    private static Integer nbEtudiants(String valeur, List<String> messages) {
        String v = ColonneSujet.simplifier(valeur);
        Integer nb = switch (v) {
            case "1", "10", "seul", "un", "unetudiant" -> 1;
            case "2", "20", "binome", "deux", "deuxetudiants" -> 2;
            default -> null;
        };
        if (nb == null) {
            messages.add(valeur.isBlank() ? "Nombre d'étudiants manquant."
                    : "Nombre d'étudiants invalide : « " + valeur + " » (1 ou 2).");
        }
        return nb;
    }

    private static List<Filiere> filieres(String valeur, Map<String, Filiere> siennes, List<String> messages) {
        Set<String> codes = new LinkedHashSet<>();
        morceaux(valeur).forEach(c -> codes.add(c.toUpperCase(Locale.ROOT)));
        if (codes.isEmpty()) {
            messages.add("Aucune filière indiquée.");
            return List.of();
        }
        List<Filiere> visees = new ArrayList<>();
        for (String code : codes) {
            Filiere f = siennes.get(code);
            if (f == null) {
                messages.add("Vous n'êtes pas responsable de la filière « " + code + " » : seules "
                        + String.join(", ", siennes.keySet().stream().sorted().toList()) + " sont acceptées.");
            } else {
                visees.add(f);
            }
        }
        return visees;
    }

    /** « GL, RT ; ER » → [GL, RT, ER]. */
    private static List<String> morceaux(String valeur) {
        List<String> resultat = new ArrayList<>();
        StringBuilder courant = new StringBuilder();
        for (char c : (valeur + ",").toCharArray()) {
            if (c == ',' || c == ';' || c == '\n') {
                String m = courant.toString().strip();
                if (!m.isEmpty()) {
                    resultat.add(m);
                }
                courant.setLength(0);
            } else {
                courant.append(c);
            }
        }
        return resultat;
    }

    private static ResponseStatusException invalide(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
