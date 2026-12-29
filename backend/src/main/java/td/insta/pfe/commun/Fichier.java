package td.insta.pfe.commun;

import java.util.Arrays;
import java.util.Objects;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Fichier retourné au navigateur, avec son nom (US-18 ; téléchargements des livrables, de
 * l’affectation et du planning) ; deux fichiers sont égaux si leurs octets le sont.
 */
public record Fichier(String nom, byte[] contenu) {

    /** La réponse qui fait télécharger le fichier sous son nom. */
    public ResponseEntity<byte[]> telechargement(MediaType type) {
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nom).build().toString())
                .body(contenu);
    }

    /** Un code (filière…) réduit aux lettres, chiffres et tirets, pour un nom de fichier. */
    public static String nomSur(String code, String parDefaut) {
        String nettoye = code.replaceAll("[^A-Za-z0-9-]", "");
        return nettoye.isEmpty() ? parDefaut : nettoye;
    }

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
