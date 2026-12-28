package td.insta.pfe.soutenance;

import static td.insta.pfe.commun.pdf.TextePdf.phrase;

import java.awt.Color;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.commun.Fichier;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.commun.pdf.DocumentPdf;
import td.insta.pfe.commun.pdf.LogoInsta;
import td.insta.pfe.commun.pdf.PolicesPdf;
import td.insta.pfe.soutenance.DestinatairesConvocations.Membre;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Le planning publié d'une filière en PDF, à afficher (US-46, H-30) : une page par jour et par salle,
 * avec le logo de l'INSTA, et sur chacune un tableau des soutenances par heure. Le document est lu
 * par tous : il ne contient que la date, l'heure, la salle, le titre du projet, le nom des étudiants
 * et celui des membres du jury (et de l'encadrant externe invité), jamais une adresse e-mail. Les
 * soutenances non placées n'y figurent pas.
 */
@Service
public class ExportPlanningService {

    /**
     * Marge du haut d'une page aux noms courts : l'en-tête y est écrit (voir {@link EnTete}). Un nom de salle
     * ou de filière long l'agrandit, pour que l'en-tête ne touche jamais le tableau.
     */
    static final float MARGE_HAUTE = 232;
    private static final float HAUT_EN_TETE = 36;
    /** Espace minimal entre le bas de l'en-tête et le haut du tableau. */
    private static final float ECART = 14;
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH);
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("H 'h' mm");
    private static final Color GRIS_CLAIR = new Color(0xE6, 0xE6, 0xE6);
    private static final Color BORDURE = new Color(0x70, 0x70, 0x70);

    private final PlanningRepository plannings;
    private final PerimetreFilieres perimetre;
    private final Clock horloge;
    private final LogoInsta logo;

    public ExportPlanningService(PlanningRepository plannings, PerimetreFilieres perimetre, Clock horloge,
            LogoInsta logo) {
        this.plannings = plannings;
        this.perimetre = perimetre;
        this.horloge = horloge;
        this.logo = logo;
    }

    /** Une soutenance placée, telle qu'elle est affichée. */
    private record Ligne(LocalDate date, String salle, LocalTime debut, LocalTime fin,
            String projet, List<String> etudiants, List<String> jury) {
    }

    private record Page(LocalDate date, String salle) {
    }

    @Transactional(readOnly = true)
    public Fichier pdf(Long utilisateurId, Long planningId) {
        Planning planning = plannings.findById(planningId).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Ce planning n'existe plus : il a été généré à nouveau ou supprimé. Rechargez la page."));
        Filiere filiere = planning.getFiliere();
        perimetre.filiere(utilisateurId, filiere.getId());
        String code = filiere.getCode();
        if (!planning.estPublie()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Seul un planning publié s'exporte en PDF : "
                    + "le planning de " + code + " est un brouillon. Publiez-le d'abord.");
        }
        if (planning.getSoutenances().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Le planning de " + code + " ne contient aucune "
                    + "soutenance placée : le PDF serait vide. Retirez la publication pour placer des soutenances, "
                    + "puis publiez à nouveau.");
        }
        Map<Page, List<Ligne>> pages = pages(planning);
        String annee = planning.getAnnee().getLibelle();
        Instant edition = horloge.instant();
        String pied = "Planning " + code + " " + annee + " · publié le "
                + date(planning.getPublieLe()) + " · édité le " + date(edition);
        Optional<Image> image = logo.image();
        // La marge de la première page est connue avant d'ouvrir le document ; celle des suivantes est
        // donnée avant chaque nouvelle page (voir ecrire).
        float premiere = new EnTete(filiere, annee, image, new Polices()).marge(pages.keySet().iterator().next(),
                PageSize.A4.getWidth() - 2 * DocumentPdf.MARGE);
        byte[] contenu = DocumentPdf.produire("Planning des soutenances " + code + " " + annee, premiere, pied,
                (document, ecrivain) -> ecrire(document, ecrivain, filiere, annee, image, pages));
        return new Fichier("planning-" + nomDeFichier(code) + "-" + annee + ".pdf", contenu);
    }

    private static Map<Page, List<Ligne>> pages(Planning planning) {
        Map<Page, List<Ligne>> pages = new LinkedHashMap<>();
        planning.getSoutenances().stream().map(ExportPlanningService::ligne)
                .sorted(Comparator.comparing(Ligne::date)
                        .thenComparing(Ligne::salle, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Ligne::debut))
                .forEach(l -> pages.computeIfAbsent(new Page(l.date(), l.salle()), p -> new ArrayList<>()).add(l));
        return pages;
    }

    private static Ligne ligne(Soutenance s) {
        List<String> jury = new ArrayList<>(DestinatairesConvocations.jury(s).stream().map(ExportPlanningService::membre)
                .toList());
        Utilisateur encadrant = s.getProjet().getEncadrant();
        if (encadrant.getRole() == Role.ENCADRANT_EXTERNE) {
            jury.add("Invité(e) : " + PlanningDtos.nom(encadrant) + ", encadrant du projet");
        }
        Creneau c = s.getCreneau();
        return new Ligne(c.getDate(), s.getSalle().getNom(), c.getHeureDebut(), c.getHeureFin(),
                s.getProjet().getSujet().getTitre(), DestinatairesConvocations.etudiants(s.getProjet()), jury);
    }

    /** « Président : Achta Adoum ». */
    private static String membre(Membre m) {
        return capitale(m.role()) + " : " + m.nom();
    }

    private static void ecrire(Document document, PdfWriter ecrivain, Filiere filiere, String annee,
            Optional<Image> image, Map<Page, List<Ligne>> pages) {
        Polices f = new Polices();
        EnTete entete = new EnTete(filiere, annee, image, f);
        ecrivain.setPageEvent(entete);
        float largeur = document.getPageSize().getWidth() - document.leftMargin() - document.rightMargin();
        boolean premiere = true;
        for (Map.Entry<Page, List<Ligne>> page : pages.entrySet()) {
            if (!premiere) {
                // La marge haute vaut pour la nouvelle page et pour ses suites.
                document.setMargins(document.leftMargin(), document.rightMargin(),
                        entete.marge(page.getKey(), largeur), document.bottomMargin());
                document.newPage();
            }
            premiere = false;
            entete.commencer(page.getKey(), ecrivain.getPageNumber());
            document.add(tableau(page.getValue(), f));
        }
    }

    private static PdfPTable tableau(List<Ligne> lignes, Polices f) {
        PdfPTable table = new PdfPTable(new float[] {13, 28, 23, 36});
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        for (String titre : List.of("Heure", "Projet", "Étudiant(s)", "Jury")) {
            PdfPCell c = cellule(phrase(titre, f.gras));
            c.setBackgroundColor(GRIS_CLAIR);
            table.addCell(c);
        }
        for (Ligne l : lignes) {
            Phrase heure = phrase(HEURE.format(l.debut()), f.heure);
            heure.add(phrase("\nà " + HEURE.format(l.fin()), f.normale));
            table.addCell(cellule(heure));
            table.addCell(cellule(phrase(l.projet(), f.normale)));
            table.addCell(cellule(phrase(String.join("\n", l.etudiants()), f.normale)));
            table.addCell(cellule(phrase(String.join("\n", l.jury()), f.normale)));
        }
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

    /** « 12 juin 2027 à 10 h 15 », à l'heure de N'Djamena. */
    private static String date(Instant instant) {
        return Formats.date(instant.atZone(Fuseau.TCHAD).toLocalDate()) + " à " + AjustementsPlanning.heure(instant);
    }

    private static String capitale(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Le code de la filière, réduit aux lettres, chiffres et tirets, pour le nom du fichier. */
    static String nomDeFichier(String code) {
        String nettoye = code.replaceAll("[^A-Za-z0-9-]", "");
        return nettoye.isEmpty() ? "filiere" : nettoye;
    }

    /** Lisibles sur une feuille affichée au mur : 12 points au moins dans le tableau. */
    private static final class Polices {
        final Font institut = PolicesPdf.police(10, false, Color.BLACK);
        final Font titre = PolicesPdf.police(14, true, Color.BLACK);
        final Font filiere = PolicesPdf.police(12, false, Color.BLACK);
        final Font bandeau = PolicesPdf.police(14, true, Color.BLACK);
        final Font grand = PolicesPdf.police(22, true, Color.BLACK);
        final Font suite = PolicesPdf.police(14, false, Color.BLACK);
        final Font heure = PolicesPdf.police(14, true, Color.BLACK);
        final Font gras = PolicesPdf.police(12, true, Color.BLACK);
        final Font normale = PolicesPdf.police(12, false, Color.BLACK);
    }

    /**
     * L'en-tête de chaque page, suite comprise : logo, filière, jour et salle. Il dit que la feuille ne
     * concerne que cette filière, car une salle peut servir à deux filières le même jour.
     */
    private static final class EnTete extends PdfPageEventHelper {
        private final Filiere filiere;
        private final String annee;
        private final Optional<Image> logo;
        private final Polices f;
        private Page page;
        private int premierePage;

        EnTete(Filiere filiere, String annee, Optional<Image> logo, Polices f) {
            this.filiere = filiere;
            this.annee = annee;
            this.logo = logo;
            this.f = f;
        }

        /** Appelé avant le contenu de chaque page jour et salle : aucune page ne se termine sans lui. */
        void commencer(Page page, int numero) {
            this.page = page;
            this.premierePage = numero;
        }

        @Override
        public void onEndPage(PdfWriter ecrivain, Document document) {
            Rectangle format = document.getPageSize();
            PdfPTable t = table(page, ecrivain.getPageNumber() > premierePage,
                    format.getWidth() - document.leftMargin() - document.rightMargin());
            t.writeSelectedRows(0, -1, document.leftMargin(), format.getHeight() - HAUT_EN_TETE,
                    ecrivain.getDirectContent());
        }

        /** La marge haute des pages de ce jour et de cette salle : la hauteur réelle de l'en-tête, suite comprise. */
        float marge(Page page, float largeur) {
            float hauteur = Math.max(table(page, false, largeur).getTotalHeight(),
                    table(page, true, largeur).getTotalHeight());
            return Math.max(MARGE_HAUTE, HAUT_EN_TETE + hauteur + ECART);
        }

        private PdfPTable table(Page page, boolean suite, float largeur) {
            PdfPTable t = new PdfPTable(new float[] {1, 5});
            t.setTotalWidth(largeur);
            t.setLockedWidth(true);

            PdfPCell image = logo.map(i -> {
                Image copie = Image.getInstance(i);
                copie.scaleToFit(68, 68);
                return new PdfPCell(copie, false);
            }).orElseGet(PdfPCell::new);
            image.setBorder(Rectangle.NO_BORDER);
            image.setVerticalAlignment(Element.ALIGN_MIDDLE);
            t.addCell(image);

            Phrase titres = phrase("Institut National Supérieur des Sciences et Techniques d'Abéché\n", f.institut);
            titres.add(phrase("Soutenances de projets de fin d'études – année " + annee + "\n", f.titre));
            titres.add(phrase("Filière " + filiere.getCode() + " – " + filiere.getNom(), f.filiere));
            PdfPCell texte = new PdfPCell(titres);
            texte.setBorder(Rectangle.NO_BORDER);
            texte.setVerticalAlignment(Element.ALIGN_MIDDLE);
            texte.setLeading(0, 1.3f);
            t.addCell(texte);

            PdfPCell bandeau = new PdfPCell(phrase("Soutenances de la filière " + filiere.getCode() + " uniquement",
                    f.bandeau));
            bandeau.setColspan(2);
            bandeau.setBorderWidth(1.5f);
            bandeau.setHorizontalAlignment(Element.ALIGN_CENTER);
            bandeau.setPadding(7);
            t.addCell(espace(10));
            t.addCell(bandeau);
            t.addCell(espace(8));

            t.addCell(ligne(phrase(capitale(JOUR.format(page.date())), f.grand)));
            Phrase salle = phrase(page.salle(), f.grand);
            if (suite) {
                salle.add(phrase(" (suite)", f.suite));
            }
            t.addCell(ligne(salle));
            return t;
        }

        private static PdfPCell ligne(Phrase contenu) {
            PdfPCell c = new PdfPCell(contenu);
            c.setColspan(2);
            c.setBorder(Rectangle.NO_BORDER);
            c.setPaddingBottom(6);
            return c;
        }

        private static PdfPCell espace(float hauteur) {
            PdfPCell c = new PdfPCell();
            c.setColspan(2);
            c.setBorder(Rectangle.NO_BORDER);
            c.setFixedHeight(hauteur);
            return c;
        }
    }
}
