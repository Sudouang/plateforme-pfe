package td.insta.pfe.compte;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Lecture d'un fichier CSV (RFC 4180) tel qu'Excel ou LibreOffice le produisent :
 * séparateur « ; », « , » ou tabulation, détecté sur la première ligne ; champs entre
 * guillemets avec « "" » pour un guillemet ; encodage UTF-8 (avec ou sans BOM) ou, à défaut,
 * Windows-1252, celui d'Excel en français.
 */
final class LecteurCsv {

    /** Un enregistrement et le numéro de la ligne du fichier où il commence (en-tête = 1). */
    record Enregistrement(int ligne, List<String> champs) {

        boolean estVide() {
            return champs.stream().allMatch(String::isBlank);
        }

        String champ(int index) {
            return index < champs.size() ? champs.get(index).strip() : "";
        }
    }

    static final class CsvInvalide extends RuntimeException {
        CsvInvalide(String message) {
            super(message);
        }
    }

    private LecteurCsv() {
    }

    static List<Enregistrement> lire(byte[] octets) {
        String texte = decoder(octets);
        if (texte.startsWith("﻿")) {
            texte = texte.substring(1);
        }
        return decouper(texte, separateur(texte));
    }

    private static String decoder(byte[] octets) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(octets)).toString();
        } catch (CharacterCodingException e) {
            return new String(octets, Charset.forName("windows-1252"));
        }
    }

    /** Le caractère le plus fréquent de la première ligne parmi « ; », « , » et tabulation. */
    private static char separateur(String texte) {
        int fin = texte.indexOf('\n');
        String entete = fin < 0 ? texte : texte.substring(0, fin);
        char choisi = ';';
        long max = entete.chars().filter(c -> c == ';').count();
        for (char candidat : new char[] {',', '\t'}) {
            long n = entete.chars().filter(c -> c == candidat).count();
            if (n > max) {
                max = n;
                choisi = candidat;
            }
        }
        return choisi;
    }

    private static List<Enregistrement> decouper(String texte, char sep) {
        List<Enregistrement> resultat = new ArrayList<>();
        List<String> champs = new ArrayList<>();
        StringBuilder champ = new StringBuilder();
        boolean entreGuillemets = false;
        int ligne = 1;
        int debut = 1;

        for (int i = 0; i < texte.length(); i++) {
            char c = texte.charAt(i);
            if (entreGuillemets) {
                if (c == '"' && i + 1 < texte.length() && texte.charAt(i + 1) == '"') {
                    champ.append('"');
                    i++;
                } else if (c == '"') {
                    entreGuillemets = false;
                } else {
                    if (c == '\n') {
                        ligne++;
                    }
                    champ.append(c);
                }
            } else if (c == '"' && champ.toString().isBlank()) {
                champ.setLength(0);
                entreGuillemets = true;
            } else if (c == sep) {
                champs.add(champ.toString());
                champ.setLength(0);
            } else if (c == '\n') {
                champs.add(champ.toString());
                resultat.add(new Enregistrement(debut, List.copyOf(champs)));
                champs.clear();
                champ.setLength(0);
                ligne++;
                debut = ligne;
            } else if (c != '\r') {
                champ.append(c);
            }
        }
        if (entreGuillemets) {
            throw new CsvInvalide("Guillemet non fermé à partir de la ligne " + debut + ".");
        }
        if (!champ.isEmpty() || !champs.isEmpty()) {
            champs.add(champ.toString());
            resultat.add(new Enregistrement(debut, List.copyOf(champs)));
        }
        return resultat;
    }
}
