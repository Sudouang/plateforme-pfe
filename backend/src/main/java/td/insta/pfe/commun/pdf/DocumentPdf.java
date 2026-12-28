package td.insta.pfe.commun.pdf;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.PageSize;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.PdfWriter;

/**
 * Un document A4 portrait avec, au bas de chaque page, un texte fixe suivi de « page N sur M » (US-18,
 * US-46). Le contenu est écrit deux fois : la première pour compter les pages, la seconde avec le
 * total, pour que le pied de page reste centré.
 */
public final class DocumentPdf {

    /** Marges latérales et basse, en points. */
    public static final float MARGE = 48;
    private static final float MARGE_BASSE = 56;
    private static final Color FILET = new Color(0xC9, 0xD3, 0xE8);

    /** Ce qui remplit le document ; il peut ajouter ses propres événements de page à l'écrivain. */
    @FunctionalInterface
    public interface Contenu {
        void ecrire(Document document, PdfWriter ecrivain);
    }

    private DocumentPdf() {
    }

    /**
     * @param titre titre des propriétés du PDF
     * @param margeHaute marge du haut, en points
     * @param pied texte du pied de page, avant « · page N sur M »
     */
    public static byte[] produire(String titre, float margeHaute, String pied, Contenu contenu) {
        byte[][] essai = new byte[1][];
        TextePdf.silencieux(() -> essai[0] = passe(titre, margeHaute, pied, contenu, 0));
        try (PdfReader lecteur = new PdfReader(essai[0])) {
            return passe(titre, margeHaute, pied, contenu, lecteur.getNumberOfPages());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] passe(String titre, float margeHaute, String pied, Contenu contenu, int total) {
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, MARGE, MARGE, margeHaute, MARGE_BASSE);
        PdfWriter ecrivain = PdfWriter.getInstance(document, sortie);
        ecrivain.setPageEvent(new PiedDePage(TextePdf.cp1252(pied), total));
        document.addTitle(TextePdf.cp1252(titre));
        document.addCreator("Plateforme PFE – INSTA");
        document.open();
        contenu.ecrire(document, ecrivain);
        document.close();
        return sortie.toByteArray();
    }

    private static final class PiedDePage extends PdfPageEventHelper {
        private final String texte;
        private final int total;

        PiedDePage(String texte, int total) {
            this.texte = texte;
            this.total = total;
        }

        @Override
        public void onEndPage(PdfWriter ecrivain, Document document) {
            Rectangle page = document.getPageSize();
            PdfPTable pied = new PdfPTable(1);
            pied.setTotalWidth(page.getWidth() - document.leftMargin() - document.rightMargin());
            int numero = ecrivain.getPageNumber();
            PdfPCell cellule = new PdfPCell(TextePdf.phrase(texte + " · page " + numero + " sur "
                    + Math.max(total, numero), PolicesPdf.police(9, false, Color.DARK_GRAY)));
            cellule.setBorder(Rectangle.TOP);
            cellule.setBorderColor(FILET);
            cellule.setHorizontalAlignment(Element.ALIGN_CENTER);
            pied.addCell(cellule);
            pied.writeSelectedRows(0, -1, document.leftMargin(), document.bottomMargin() - 10,
                    ecrivain.getDirectContent());
        }
    }
}
