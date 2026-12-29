package td.insta.pfe.commun.pdf;

import static td.insta.pfe.commun.pdf.TextePdf.phrase;

import java.awt.Color;
import java.util.Optional;

import org.openpdf.text.Element;
import org.openpdf.text.Image;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;

/** L'en-tête des documents de l'INSTA (US-46, US-51) : le logo à gauche, l'institut et deux lignes à droite. */
public final class EnTeteInsta {

    private static final float COTE_LOGO = 68;

    private EnTeteInsta() {
    }

    /** Une table de deux colonnes, à compléter ou à ajouter telle quelle ; sans image si le logo manque. */
    public static PdfPTable table(Optional<Image> logo, String titre, String sousTitre) {
        PdfPTable t = new PdfPTable(new float[] {1, 5});
        PdfPCell image = logo.map(i -> {
            Image copie = Image.getInstance(i);
            copie.scaleToFit(COTE_LOGO, COTE_LOGO);
            return new PdfPCell(copie, false);
        }).orElseGet(PdfPCell::new);
        image.setBorder(Rectangle.NO_BORDER);
        image.setVerticalAlignment(Element.ALIGN_MIDDLE);
        t.addCell(image);

        Phrase lignes = phrase("Institut National Supérieur des Sciences et Techniques d'Abéché\n",
                PolicesPdf.police(10, false, Color.BLACK));
        lignes.add(phrase(titre + "\n", PolicesPdf.police(14, true, Color.BLACK)));
        lignes.add(phrase(sousTitre, PolicesPdf.police(12, false, Color.BLACK)));
        PdfPCell texte = new PdfPCell(lignes);
        texte.setBorder(Rectangle.NO_BORDER);
        texte.setVerticalAlignment(Element.ALIGN_MIDDLE);
        texte.setLeading(0, 1.3f);
        t.addCell(texte);
        return t;
    }
}
