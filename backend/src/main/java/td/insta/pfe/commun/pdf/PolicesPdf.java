package td.insta.pfe.commun.pdf;

import java.awt.Color;
import java.io.IOException;
import java.io.UncheckedIOException;

import org.openpdf.text.Font;
import org.openpdf.text.pdf.BaseFont;

/**
 * Helvetica en Cp1252 : accents, « », œ et tirets français compris, sans police à embarquer (US-18,
 * US-46). Les autres caractères passent par {@link TextePdf}.
 */
public final class PolicesPdf {

    private PolicesPdf() {
    }

    public static Font police(float taille, boolean gras, Color couleur) {
        try {
            BaseFont base = BaseFont.createFont(gras ? BaseFont.HELVETICA_BOLD : BaseFont.HELVETICA, BaseFont.CP1252,
                    BaseFont.NOT_EMBEDDED);
            return new Font(base, taille, Font.NORMAL, couleur);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
