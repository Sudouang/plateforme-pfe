package td.insta.pfe.commun.pdf;

import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.text.Normalizer;
import java.util.BitSet;
import java.util.Set;
import java.util.TreeSet;

import org.openpdf.text.Font;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Texte écrit dans un PDF avec les polices de {@link PolicesPdf} (Helvetica en Cp1252, US-46). Un
 * caractère absent de Cp1252 ne doit jamais disparaître en silence : l'espace fine insécable devient
 * une espace insécable, le trait d'union insécable un trait d'union, et tout autre caractère absent
 * (« ≤ », une lettre arabe…) un « ? », signalé dans le journal par son seul code, sans le texte qui le
 * contient (il peut s'agir d'un nom ou d'un titre).
 */
public final class TextePdf {

    private static final Logger LOG = LoggerFactory.getLogger(TextePdf.class);
    private static final BitSet CP1252 = new BitSet(0x10000);
    /** Vrai pendant la passe qui compte les pages : l'avertissement ne sort qu'une fois. */
    private static final ThreadLocal<Boolean> SILENCE = ThreadLocal.withInitial(() -> false);

    static {
        CharsetEncoder codeur = Charset.forName("windows-1252").newEncoder();
        for (char c = 0x20; c < 0xFFFF; c++) {
            if (!Character.isSurrogate(c) && codeur.canEncode(c)) {
                CP1252.set(c);
            }
        }
        CP1252.set('\n');
        CP1252.set('\t');
        CP1252.clear(0x7F);
    }

    private TextePdf() {
    }

    /** Le texte, réduit aux caractères que la police sait afficher. */
    public static String cp1252(String texte) {
        if (texte == null || texte.isEmpty()) {
            return texte;
        }
        String compose = Normalizer.normalize(texte, Normalizer.Form.NFC);
        StringBuilder sortie = new StringBuilder(compose.length());
        Set<String> absents = new TreeSet<>();
        compose.codePoints().forEach(c -> {
            if (c == 0x202F) {
                sortie.append('\u00A0');
            } else if (c == 0x2011) {
                sortie.append('-');
            } else if (c < 0x10000 && CP1252.get(c)) {
                sortie.appendCodePoint(c);
            } else {
                sortie.append('?');
                absents.add("U+%04X".formatted(c));
            }
        });
        if (!absents.isEmpty() && !SILENCE.get()) {
            LOG.warn("PDF : caractère(s) absent(s) de la police remplacé(s) par « ? » : {}.", String.join(", ", absents));
        }
        return sortie.toString();
    }

    static void silencieux(Runnable action) {
        SILENCE.set(true);
        try {
            action.run();
        } finally {
            SILENCE.remove();
        }
    }

    public static Phrase phrase(String texte, Font police) {
        return new Phrase(cp1252(texte), police);
    }

    public static Paragraph paragraphe(String texte, Font police) {
        return new Paragraph(cp1252(texte), police);
    }
}
