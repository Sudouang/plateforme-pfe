package td.insta.pfe.livrable;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** Formats acceptés pour un livrable (US-27), reconnus à l'extension et aux premiers octets. */
public enum Format {
    PDF(".pdf", "application/pdf", new byte[][] {{'%', 'P', 'D', 'F', '-'}}),
    ZIP(".zip", "application/zip", new byte[][] {{'P', 'K', 3, 4}, {'P', 'K', 5, 6}});

    private final String extension;
    private final String typeMime;
    private final byte[][] signatures;

    Format(String extension, String typeMime, byte[][] signatures) {
        this.extension = extension;
        this.typeMime = typeMime;
        this.signatures = signatures;
    }

    public String getExtension() {
        return extension;
    }

    public String getTypeMime() {
        return typeMime;
    }

    /** Le format du fichier, si son extension et son contenu concordent. */
    public static Optional<Format> de(String nomFichier, byte[] contenu) {
        String nom = nomFichier == null ? "" : nomFichier.toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(f -> nom.endsWith(f.extension))
                .filter(f -> Arrays.stream(f.signatures).anyMatch(s -> commencePar(contenu, s)))
                .findFirst();
    }

    private static boolean commencePar(byte[] contenu, byte[] signature) {
        return contenu.length >= signature.length
                && Arrays.equals(contenu, 0, signature.length, signature, 0, signature.length);
    }
}
