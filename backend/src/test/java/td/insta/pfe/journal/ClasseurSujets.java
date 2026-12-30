package td.insta.pfe.journal;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Un classeur d'import de sujets, pour les essais du journal (US-55). */
final class ClasseurSujets {

    private static final String[] ENTETE = {"Titre", "Encadrant (e-mail)", "Domaine", "Étudiants", "Filières",
            "Description", "Objectifs"};

    private ClasseurSujets() {
    }

    static byte[] de(String[]... sujets) throws IOException {
        try (XSSFWorkbook classeur = new XSSFWorkbook(); ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            Sheet feuille = classeur.createSheet("Sujets");
            remplir(feuille.createRow(0), ENTETE);
            for (String[] sujet : sujets) {
                remplir(feuille.createRow(feuille.getLastRowNum() + 1), sujet);
            }
            classeur.write(sortie);
            return sortie.toByteArray();
        }
    }

    private static void remplir(Row ligne, String... valeurs) {
        for (int i = 0; i < valeurs.length; i++) {
            ligne.createCell(i).setCellValue(valeurs[i]);
        }
    }
}
