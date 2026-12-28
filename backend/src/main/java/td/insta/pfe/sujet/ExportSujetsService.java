package td.insta.pfe.sujet;

import static td.insta.pfe.commun.pdf.TextePdf.paragraphe;
import static td.insta.pfe.commun.pdf.TextePdf.phrase;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.openpdf.text.Font;
import org.openpdf.text.Paragraph;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.commun.pdf.DocumentPdf;
import td.insta.pfe.commun.Fichier;
import td.insta.pfe.commun.pdf.PolicesPdf;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.sujet.PerimetreResponsable.Perimetre;

/**
 * Exports du responsable de filière (US-18, BF-05). L'Excel sert au suivi : tous les sujets de ses
 * filières sauf les brouillons, avec statut et décision. Le PDF est le catalogue des sujets validés,
 * à afficher ou à distribuer aux étudiants.
 */
@Service
@Transactional(readOnly = true)
public class ExportSujetsService {

    /** Heure légale du Tchad, pour les dates écrites dans les fichiers. */
    static final ZoneId FUSEAU = Fuseau.TCHAD;

    private static final Map<StatutSujet, String> LIBELLES = new EnumMap<>(Map.of(
            StatutSujet.BROUILLON, "Brouillon",
            StatutSujet.SOUMIS, "En attente de validation",
            StatutSujet.VALIDE, "Validé",
            StatutSujet.REFUSE, "Refusé",
            StatutSujet.AFFECTE, "Affecté",
            StatutSujet.NON_RETENU, "Non retenu",
            StatutSujet.ARCHIVE, "Archivé"));

    /** Colonnes du suivi qui ne sont pas reprises à l'import. */
    private static final List<String> COLONNES_SUIVI = List.of("Statut", "Nom de l'encadrant", "Soumis le",
            "Décidé par", "Décidé le", "Motif du refus", "Entreprise");

    private final SujetRepository sujets;
    private final PerimetreResponsable perimetres;

    public ExportSujetsService(SujetRepository sujets, PerimetreResponsable perimetres) {
        this.sujets = sujets;
        this.perimetres = perimetres;
    }

    // ---------- Excel ----------

    public Fichier excel(Long responsableId) {
        Perimetre p = perimetres.de(responsableId);
        List<Sujet> liste = trier(sujets.deFilieres(p.annee().getId(), p.filiereIds()));
        try (XSSFWorkbook classeur = new XSSFWorkbook()) {
            Sheet feuille = classeur.createSheet("Sujets " + p.annee().getLibelle());
            Styles styles = new Styles(classeur);
            entete(feuille, styles, true);
            int numero = 1;
            for (Sujet s : liste) {
                Row ligne = feuille.createRow(numero++);
                int c = remplir(ligne, s, styles);
                texte(ligne, c++, LIBELLES.get(s.getStatut()), styles.texte);
                texte(ligne, c++, s.getAuteur().getPrenom() + " " + s.getAuteur().getNom(), styles.texte);
                date(ligne, c++, s.getDateSoumission(), styles.date);
                texte(ligne, c++, s.getDecideur() == null ? ""
                        : s.getDecideur().getPrenom() + " " + s.getDecideur().getNom(), styles.texte);
                date(ligne, c++, s.getDateDecision(), styles.date);
                texte(ligne, c++, s.getStatut() == StatutSujet.REFUSE ? s.getMotifRefus() : "", styles.texte);
                texte(ligne, c, s.getEntreprise(), styles.texte);
            }
            finir(feuille, ColonneSujet.values().length + COLONNES_SUIVI.size(), liste.size());
            return new Fichier("sujets-" + p.annee().getLibelle() + ".xlsx", octets(classeur));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Fichier vide à remplir pour l'import, avec une ligne d'exemple fictive. */
    public Fichier modele() {
        try (XSSFWorkbook classeur = new XSSFWorkbook()) {
            Sheet feuille = classeur.createSheet("Sujets");
            Styles styles = new Styles(classeur);
            entete(feuille, styles, false);
            Row exemple = feuille.createRow(1);
            String[] valeurs = {"Application de suivi des stocks d'une pharmacie", "enseignant@insta.td",
                "Génie logiciel", "2", "GL, RT", "Angular, Spring Boot",
                "La pharmacie suit ses stocks sur papier. Le projet consiste à…",
                "Analyser l'existant ; concevoir et réaliser l'application ; la tester.", "Bases de Java"};
            for (int i = 0; i < valeurs.length; i++) {
                texte(exemple, i, valeurs[i], styles.texte);
            }
            finir(feuille, ColonneSujet.values().length, 1);
            return new Fichier("modele-import-sujets.xlsx", octets(classeur));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void entete(Sheet feuille, Styles styles, boolean suivi) {
        Row entete = feuille.createRow(0);
        int c = 0;
        for (ColonneSujet col : ColonneSujet.values()) {
            texte(entete, c++, col.intitule + (col.obligatoire ? "" : " (facultatif)"), styles.entete);
        }
        if (suivi) {
            for (String intitule : COLONNES_SUIVI) {
                texte(entete, c++, intitule, styles.entete);
            }
        }
        feuille.createFreezePane(1, 1);
    }

    /** Les colonnes reprises à l'import, dans l'ordre de {@link ColonneSujet}. */
    private static int remplir(Row ligne, Sujet s, Styles styles) {
        int c = 0;
        for (ColonneSujet col : ColonneSujet.values()) {
            String valeur = switch (col) {
                case TITRE -> s.getTitre();
                case ENCADRANT -> s.getAuteur().getEmail();
                case DOMAINE -> s.getDomaine();
                case ETUDIANTS -> null;
                case FILIERES -> codes(s);
                case TECHNOLOGIES -> String.join(", ", s.getTechnologies());
                case DESCRIPTION -> s.getDescription();
                case OBJECTIFS -> s.getObjectifs();
                case PREREQUIS -> s.getPrerequis() == null ? "" : s.getPrerequis();
            };
            if (col == ColonneSujet.ETUDIANTS) {
                Cell cell = ligne.createCell(c++);
                cell.setCellValue(s.getNbEtudiants());
                cell.setCellStyle(styles.texte);
            } else {
                // Une valeur commençant par « = » reste du texte : setCellValue(String) n'écrit jamais de formule.
                texte(ligne, c++, valeur, styles.texte);
            }
        }
        return c;
    }

    private static void texte(Row ligne, int colonne, String valeur, CellStyle style) {
        Cell cell = ligne.createCell(colonne);
        cell.setCellValue(valeur == null ? "" : valeur);
        cell.setCellStyle(style);
    }

    private static void date(Row ligne, int colonne, Instant instant, CellStyle style) {
        Cell cell = ligne.createCell(colonne);
        if (instant != null) {
            cell.setCellValue(LocalDateTime.ofInstant(instant, FUSEAU));
        }
        cell.setCellStyle(style);
    }

    /** Largeurs lisibles, filtre automatique sur l'en-tête. */
    private static void finir(Sheet feuille, int colonnes, int lignes) {
        for (int c = 0; c < colonnes; c++) {
            feuille.setColumnWidth(c, 256 * (c == 0 ? 50 : 22));
        }
        feuille.setAutoFilter(new CellRangeAddress(0, Math.max(lignes, 1), 0, colonnes - 1));
    }

    private static byte[] octets(Workbook classeur) throws IOException {
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        classeur.write(sortie);
        return sortie.toByteArray();
    }

    /** Styles partagés : en créer un par cellule ferait vite dépasser la limite d'Excel. */
    private static final class Styles {
        final CellStyle entete;
        final CellStyle texte;
        final CellStyle date;

        Styles(Workbook classeur) {
            org.apache.poi.ss.usermodel.Font gras = classeur.createFont();
            gras.setBold(true);
            entete = classeur.createCellStyle();
            entete.setFont(gras);
            texte = classeur.createCellStyle();
            texte.setWrapText(false);
            date = classeur.createCellStyle();
            date.setDataFormat(classeur.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy hh:mm"));
        }
    }

    // ---------- PDF ----------

    public Fichier pdf(Long responsableId) {
        Perimetre p = perimetres.de(responsableId);
        List<Sujet> valides = trier(sujets.deFilieres(p.annee().getId(), p.filiereIds()).stream()
                .filter(s -> s.getStatut() == StatutSujet.VALIDE).toList());
        String annee = p.annee().getLibelle();
        byte[] contenu = DocumentPdf.produire("Catalogue des sujets de PFE " + annee, 56,
                "Plateforme PFE – INSTA · catalogue des sujets " + annee, (document, ecrivain) -> {
                    Polices f = new Polices();
                    document.add(paragraphe("Institut National Supérieur des Sciences et Techniques d'Abéché",
                            f.petite));
                    Paragraph titre = paragraphe("Catalogue des sujets de PFE – année " + annee, f.titre);
                    titre.setSpacingBefore(6);
                    document.add(titre);
                    String filieres = p.filieres().stream().map(fi -> fi.getCode() + " – " + fi.getNom())
                            .collect(Collectors.joining(" ; "));
                    Paragraph sousTitre = paragraphe("Filières : " + filieres + ". " + valides.size() + " sujet"
                            + (valides.size() > 1 ? "s" : "") + " validé" + (valides.size() > 1 ? "s" : "") + ", au "
                            + LocalDate.now(FUSEAU).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH))
                            + ".", f.normale);
                    sousTitre.setSpacingAfter(12);
                    document.add(sousTitre);

                    if (valides.isEmpty()) {
                        document.add(paragraphe("Aucun sujet n'a encore été validé pour ces filières.", f.normale));
                    }
                    int numero = 1;
                    for (Sujet s : valides) {
                        document.add(fiche(numero++, s, f));
                    }
                });
        return new Fichier("catalogue-sujets-" + annee + ".pdf", contenu);
    }

    /** Un sujet = un tableau d'une colonne, qui n'est pas coupé entre deux pages s'il tient sur une. */
    private static PdfPTable fiche(int numero, Sujet s, Polices f) {
        PdfPTable table = new PdfPTable(1);
        table.setWidthPercentage(100);
        table.setSpacingAfter(10);
        table.setKeepTogether(true);

        PdfPCell entete = new PdfPCell(phrase(numero + ". " + s.getTitre(), f.titreSujet));
        entete.setBackgroundColor(new Color(0xEE, 0xF2, 0xFB));
        entete.setPadding(8);
        entete.setBorderColor(new Color(0xC9, 0xD3, 0xE8));
        table.addCell(entete);

        Paragraph corps = new Paragraph();
        corps.add(phrase("Encadrant : ", f.gras));
        corps.add(phrase(s.getAuteur().getPrenom() + " " + s.getAuteur().getNom()
                + (s.getEntreprise() == null ? "" : " (" + s.getEntreprise() + ")") + "\n", f.normale));
        corps.add(phrase("Domaine : ", f.gras));
        corps.add(phrase(s.getDomaine() + "    ", f.normale));
        corps.add(phrase("Étudiants : ", f.gras));
        corps.add(phrase((s.getNbEtudiants() == 1 ? "un étudiant seul" : "un binôme") + "    ", f.normale));
        corps.add(phrase("Filières : ", f.gras));
        corps.add(phrase(codes(s) + "\n", f.normale));
        if (!s.getTechnologies().isEmpty()) {
            corps.add(phrase("Technologies : ", f.gras));
            corps.add(phrase(String.join(", ", s.getTechnologies()) + "\n", f.normale));
        }
        corps.add(phrase("\nDescription\n", f.gras));
        corps.add(phrase(s.getDescription() + "\n", f.normale));
        corps.add(phrase("\nObjectifs\n", f.gras));
        corps.add(phrase(s.getObjectifs() + "\n", f.normale));
        if (s.getPrerequis() != null) {
            corps.add(phrase("\nPrérequis\n", f.gras));
            corps.add(phrase(s.getPrerequis(), f.normale));
        }
        corps.setLeading(14);
        PdfPCell cellule = new PdfPCell();
        cellule.addElement(corps);
        cellule.setPadding(8);
        cellule.setPaddingTop(2);
        cellule.setBorderColor(new Color(0xC9, 0xD3, 0xE8));
        table.addCell(cellule);
        return table;
    }

    /** Les polices du catalogue, toutes en Helvetica (voir {@link PolicesPdf}). */
    private static final class Polices {
        final Font titre = PolicesPdf.police(16, true, new Color(0x1F, 0x3C, 0x88));
        final Font titreSujet = PolicesPdf.police(12, true, new Color(0x1F, 0x3C, 0x88));
        final Font gras = PolicesPdf.police(10, true, Color.BLACK);
        final Font normale = PolicesPdf.police(10, false, Color.BLACK);
        final Font petite = PolicesPdf.police(9, false, Color.DARK_GRAY);
    }

    // ---------- Commun ----------

    private static List<Sujet> trier(List<Sujet> liste) {
        return liste.stream().sorted(Comparator.comparing((Sujet s) -> s.getTitre().toLowerCase(Locale.ROOT)))
                .toList();
    }

    private static String codes(Sujet s) {
        return s.getFilieres().stream().map(Filiere::getCode).sorted().collect(Collectors.joining(", "));
    }
}
