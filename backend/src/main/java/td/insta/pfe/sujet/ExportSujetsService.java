package td.insta.pfe.sujet;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.commun.Fuseau;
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

    /** Fichier retourné au navigateur, avec son nom ; deux fichiers sont égaux si leurs octets le sont. */
    public record Fichier(String nom, byte[] contenu) {

        @Override
        public boolean equals(Object autre) {
            return autre instanceof Fichier f && Objects.equals(nom, f.nom) && Arrays.equals(contenu, f.contenu);
        }

        @Override
        public int hashCode() {
            return 31 * Objects.hashCode(nom) + Arrays.hashCode(contenu);
        }

        @Override
        public String toString() {
            return "Fichier[nom=" + nom + ", " + (contenu == null ? 0 : contenu.length) + " octets]";
        }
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
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 48, 48, 56, 56);
        PdfWriter ecrivain = PdfWriter.getInstance(document, sortie);
        ecrivain.setPageEvent(new PiedDePage(p.annee().getLibelle()));
        document.addTitle("Catalogue des sujets de PFE " + p.annee().getLibelle());
        document.addCreator("Plateforme PFE – INSTA");
        document.open();

        Polices f = new Polices();
        document.add(new Paragraph("Institut National Supérieur des Sciences et Techniques d'Abéché", f.petite));
        Paragraph titre = new Paragraph("Catalogue des sujets de PFE – année " + p.annee().getLibelle(), f.titre);
        titre.setSpacingBefore(6);
        document.add(titre);
        String filieres = p.filieres().stream().map(fi -> fi.getCode() + " – " + fi.getNom())
                .collect(Collectors.joining(" ; "));
        Paragraph sousTitre = new Paragraph("Filières : " + filieres + ". " + valides.size() + " sujet"
                + (valides.size() > 1 ? "s" : "") + " validé" + (valides.size() > 1 ? "s" : "") + ", au "
                + LocalDate.now(FUSEAU).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)) + ".",
                f.normale);
        sousTitre.setSpacingAfter(12);
        document.add(sousTitre);

        if (valides.isEmpty()) {
            document.add(new Paragraph("Aucun sujet n'a encore été validé pour ces filières.", f.normale));
        }
        int numero = 1;
        for (Sujet s : valides) {
            document.add(fiche(numero++, s, f));
        }
        document.close();
        return new Fichier("catalogue-sujets-" + p.annee().getLibelle() + ".pdf", sortie.toByteArray());
    }

    /** Un sujet = un tableau d'une colonne, qui n'est pas coupé entre deux pages s'il tient sur une. */
    private static PdfPTable fiche(int numero, Sujet s, Polices f) {
        PdfPTable table = new PdfPTable(1);
        table.setWidthPercentage(100);
        table.setSpacingAfter(10);
        table.setKeepTogether(true);

        PdfPCell entete = new PdfPCell(new Phrase(numero + ". " + s.getTitre(), f.titreSujet));
        entete.setBackgroundColor(new Color(0xEE, 0xF2, 0xFB));
        entete.setPadding(8);
        entete.setBorderColor(new Color(0xC9, 0xD3, 0xE8));
        table.addCell(entete);

        Paragraph corps = new Paragraph();
        corps.add(new Phrase("Encadrant : ", f.gras));
        corps.add(new Phrase(s.getAuteur().getPrenom() + " " + s.getAuteur().getNom()
                + (s.getEntreprise() == null ? "" : " (" + s.getEntreprise() + ")") + "\n", f.normale));
        corps.add(new Phrase("Domaine : ", f.gras));
        corps.add(new Phrase(s.getDomaine() + "    ", f.normale));
        corps.add(new Phrase("Étudiants : ", f.gras));
        corps.add(new Phrase((s.getNbEtudiants() == 1 ? "un étudiant seul" : "un binôme") + "    ", f.normale));
        corps.add(new Phrase("Filières : ", f.gras));
        corps.add(new Phrase(codes(s) + "\n", f.normale));
        if (!s.getTechnologies().isEmpty()) {
            corps.add(new Phrase("Technologies : ", f.gras));
            corps.add(new Phrase(String.join(", ", s.getTechnologies()) + "\n", f.normale));
        }
        corps.add(new Phrase("\nDescription\n", f.gras));
        corps.add(new Phrase(s.getDescription() + "\n", f.normale));
        corps.add(new Phrase("\nObjectifs\n", f.gras));
        corps.add(new Phrase(s.getObjectifs() + "\n", f.normale));
        if (s.getPrerequis() != null) {
            corps.add(new Phrase("\nPrérequis\n", f.gras));
            corps.add(new Phrase(s.getPrerequis(), f.normale));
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

    /** Helvetica en Cp1252 : accents, « », œ et tirets français compris, sans police à embarquer. */
    private static final class Polices {
        final Font titre = police(16, Font.BOLD, new Color(0x1F, 0x3C, 0x88));
        final Font titreSujet = police(12, Font.BOLD, new Color(0x1F, 0x3C, 0x88));
        final Font gras = police(10, Font.BOLD, Color.BLACK);
        final Font normale = police(10, Font.NORMAL, Color.BLACK);
        final Font petite = police(9, Font.NORMAL, Color.DARK_GRAY);

        private static Font police(float taille, int style, Color couleur) {
            try {
                BaseFont base = BaseFont.createFont(style == Font.BOLD ? BaseFont.HELVETICA_BOLD : BaseFont.HELVETICA,
                        BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
                return new Font(base, taille, Font.NORMAL, couleur);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    /** « Catalogue des sujets 2025-2026 – page 2 » en bas de chaque page. */
    private static final class PiedDePage extends PdfPageEventHelper {
        private final String annee;

        PiedDePage(String annee) {
            this.annee = annee;
        }

        @Override
        public void onEndPage(PdfWriter ecrivain, Document document) {
            Rectangle page = document.getPageSize();
            PdfPTable pied = new PdfPTable(1);
            pied.setTotalWidth(page.getWidth() - document.leftMargin() - document.rightMargin());
            PdfPCell cellule = new PdfPCell(new Phrase("Plateforme PFE – INSTA · catalogue des sujets " + annee
                    + " · page " + ecrivain.getPageNumber(), new Polices().petite));
            cellule.setBorder(Rectangle.TOP);
            cellule.setBorderColor(new Color(0xC9, 0xD3, 0xE8));
            cellule.setHorizontalAlignment(Element.ALIGN_CENTER);
            pied.addCell(cellule);
            pied.writeSelectedRows(0, -1, document.leftMargin(), document.bottomMargin() - 10,
                    ecrivain.getDirectContent());
        }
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
