package td.insta.pfe.evaluation;

import static td.insta.pfe.commun.pdf.TextePdf.phrase;

import java.awt.Color;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.commun.Fichier;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.pdf.DocumentPdf;
import td.insta.pfe.commun.pdf.EnTeteInsta;
import td.insta.pfe.commun.pdf.LogoInsta;
import td.insta.pfe.commun.pdf.PolicesPdf;
import td.insta.pfe.evaluation.ResultatsDtos.ResultatJure;
import td.insta.pfe.evaluation.ResultatsDtos.ResultatSoutenance;
import td.insta.pfe.soutenance.Planning;
import td.insta.pfe.soutenance.RoleJury;
import td.insta.pfe.soutenance.Soutenance;
import td.insta.pfe.soutenance.SoutenanceRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;

/**
 * Le procès-verbal d'une soutenance en PDF (US-51), avec un modèle provisoire : celui de l'INSTA n'est
 * pas encore connu. Il n'existe que si la note finale existe, et la note vient de {@link ResultatsService} :
 * le PDF et la page « Résultats » ne peuvent pas se contredire. Rien n'est enregistré.
 *
 * <p>Il ne montre ni les notes de chaque juré, ni adresse e-mail, ni mention (« Bien »…), qu'aucune règle
 * de l'INSTA ne définit.
 */
@Service
@Transactional(readOnly = true)
public class ProcesVerbalService {

    static final String MODELE_PROVISOIRE = "Modèle provisoire";
    /** Vrai jusqu'à la validation des notes, qui retirera cette mention (US-52). */
    static final String NON_VALIDEES = "Projet – notes non validées";

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("H 'h' mm");
    private static final float MARGE_HAUTE = 40;
    private static final float HAUTEUR_SIGNATURE = 50;
    private static final Color GRIS_CLAIR = new Color(0xE6, 0xE6, 0xE6);
    private static final Color BORDURE = new Color(0x70, 0x70, 0x70);

    private final SoutenanceRepository soutenances;
    private final PerimetreFilieres perimetre;
    private final ResultatsService resultats;
    private final LogoInsta logo;
    private final Clock horloge;

    public ProcesVerbalService(SoutenanceRepository soutenances, PerimetreFilieres perimetre,
            ResultatsService resultats, LogoInsta logo, Clock horloge) {
        this.soutenances = soutenances;
        this.perimetre = perimetre;
        this.resultats = resultats;
        this.logo = logo;
        this.horloge = horloge;
    }

    public Fichier pdf(Long utilisateurId, Long soutenanceId) {
        List<Long> filieres = perimetre.de(utilisateurId).stream().map(Filiere::getId).toList();
        // La même réponse pour une soutenance inconnue et pour celle d'une autre filière : rien n'est révélé.
        Soutenance soutenance = soutenances.findById(soutenanceId)
                .filter(s -> filieres.contains(s.getPlanning().getFiliere().getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Cette soutenance n'existe pas, ou elle n'est pas dans vos filières."));
        Planning planning = soutenance.getPlanning();
        if (!planning.estPublie() || !planning.getAnnee().isActive()) {
            throw refus("le planning de la soutenance n'est pas publié pour l'année active.");
        }
        ResultatSoutenance resultat = resultats.resultat(utilisateurId, soutenance);
        if (resultat.notesAttendues() == 0) {
            throw refus("la filière n'a pas de grille d'évaluation.");
        }
        if (resultat.noteFinale() == null) {
            throw refus("il n'y a pas encore de note finale (" + resultat.notesSaisies() + " sur "
                    + resultat.notesAttendues() + " notes saisies). Tous les membres du jury doivent avoir noté "
                    + "tous les critères.");
        }
        Filiere filiere = planning.getFiliere();
        String annee = planning.getAnnee().getLibelle();
        String pied = MODELE_PROVISOIRE + " · " + NON_VALIDEES + " · édité le " + Formats.dateHeure(horloge.instant());
        byte[] contenu = DocumentPdf.produire("Procès-verbal de soutenance " + filiere.getCode() + " " + annee,
                MARGE_HAUTE, pied, (document, ecrivain) -> ecrire(document, filiere, annee, resultat));
        return new Fichier("proces-verbal-" + Fichier.nomSur(filiere.getCode(), "filiere") + "-" + annee
                + "-soutenance-" + soutenanceId + ".pdf", contenu);
    }

    private void ecrire(Document document, Filiere filiere, String annee, ResultatSoutenance r) {
        PdfPTable entete = EnTeteInsta.table(logo.image(), "Projets de fin d'études – année " + annee,
                "Filière " + filiere.getCode() + " – " + filiere.getNom());
        entete.setWidthPercentage(100);
        document.add(entete);

        Phrase mentions = phrase(MODELE_PROVISOIRE + "\n", police(14, true));
        mentions.add(phrase(NON_VALIDEES, police(14, true)));
        document.add(centre(mentions, true));

        document.add(centre(phrase("Procès-verbal de soutenance", police(20, true)), false));

        PdfPTable infos = tableau(new float[] {24, 76});
        info(infos, "Année universitaire", annee);
        info(infos, "Filière", filiere.getCode() + " – " + filiere.getNom());
        info(infos, "Projet", r.projet());
        info(infos, r.etudiants().size() > 1 ? "Étudiants" : "Étudiant(e)", String.join("\n", r.etudiants()));
        info(infos, "Date", JOUR.format(r.date()));
        info(infos, "Heures", "de " + HEURE.format(r.heureDebut()) + " à " + HEURE.format(r.heureFin()));
        info(infos, "Salle", r.salle());
        document.add(infos);

        document.add(centre(phrase("Note finale : " + note(r.noteFinale()) + " / 20", police(18, true)), true));

        PdfPTable jury = tableau(new float[] {24, 38, 38});
        // Toutes les signatures restent sur la même page, sous leur en-tête.
        jury.setKeepTogether(true);
        for (String colonne : List.of("Jury", "Nom", "Signature")) {
            PdfPCell c = cellule(phrase(colonne, police(12, true)));
            c.setBackgroundColor(GRIS_CLAIR);
            jury.addCell(c);
        }
        for (ResultatJure j : r.jury()) {
            for (String texte : List.of(role(j.role()), j.nom(), "")) {
                PdfPCell c = cellule(phrase(texte, police(12, false)));
                c.setMinimumHeight(HAUTEUR_SIGNATURE);
                c.setVerticalAlignment(Element.ALIGN_MIDDLE);
                jury.addCell(c);
            }
        }
        document.add(jury);
    }

    /** « 13,50 » : toujours deux décimales, comme sur la page. */
    private static String note(BigDecimal note) {
        return note.toPlainString().replace('.', ',');
    }

    private static String role(RoleJury role) {
        return switch (role) {
            case PRESIDENT -> "Président";
            case RAPPORTEUR -> "Rapporteur";
            case ENCADRANT -> "Encadrant";
            case EXAMINATEUR -> "Examinateur";
        };
    }

    private static void info(PdfPTable table, String libelle, String valeur) {
        table.addCell(cellule(phrase(libelle, police(12, true))));
        table.addCell(cellule(phrase(valeur, police(12, false))));
    }

    /** Une ligne centrée sur toute la largeur, encadrée ou non. */
    private static PdfPTable centre(Phrase contenu, boolean encadre) {
        PdfPTable table = tableau(new float[] {1});
        PdfPCell c = cellule(contenu);
        if (encadre) {
            c.setBorderWidth(1.5f);
        } else {
            c.setBorder(Rectangle.NO_BORDER);
        }
        c.setHorizontalAlignment(Element.ALIGN_CENTER);
        table.addCell(c);
        return table;
    }

    private static PdfPTable tableau(float[] colonnes) {
        PdfPTable table = new PdfPTable(colonnes);
        table.setWidthPercentage(100);
        table.setSpacingBefore(14);
        return table;
    }

    private static PdfPCell cellule(Phrase contenu) {
        PdfPCell c = new PdfPCell(contenu);
        c.setPadding(6);
        c.setPaddingBottom(8);
        c.setBorderColor(BORDURE);
        c.setLeading(0, 1.25f);
        return c;
    }

    private static Font police(float taille, boolean gras) {
        return PolicesPdf.police(taille, gras, Color.BLACK);
    }

    private static ResponseStatusException refus(String raison) {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Le procès-verbal n'est pas disponible : " + raison);
    }
}
