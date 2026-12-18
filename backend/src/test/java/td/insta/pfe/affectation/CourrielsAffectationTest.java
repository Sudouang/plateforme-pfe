package td.insta.pfe.affectation;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;

import org.junit.jupiter.api.Test;

import td.insta.pfe.affectation.EvenementsAffectation.Avis;
import td.insta.pfe.affectation.EvenementsAffectation.AvisEncadrant;
import td.insta.pfe.affectation.EvenementsAffectation.AvisEtudiant;
import td.insta.pfe.affectation.EvenementsAffectation.ProjetConfie;
import td.insta.pfe.courriel.CourrielService;

/** US-24 : étudiants et encadrants sont prévenus de la publication et des ajustements. */
class CourrielsAffectationTest {

    private final CourrielService courriels = mock(CourrielService.class);
    private final CourrielsAffectation envoi = new CourrielsAffectation(courriels, "http://pfe.test/");

    @Test
    void annonceLeSujetALEtudiant() {
        envoi.envoyerAvisEtudiant(new AvisEtudiant("gl-001@insta.example", "Issa", "GL", Avis.PUBLIE,
                "Plateforme de covoiturage", "Moussa Idriss", null, "Zara Djibrine"));
        verify(courriels).envoyerSecondaire(eq("gl-001@insta.example"), eq("Votre sujet de PFE – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Bonjour Issa") && t.contains("L'affectation des sujets de GL est publiée")
                        && t.contains("« Plateforme de covoiturage »\nEncadrant : Moussa Idriss\n")
                        && t.contains("En binôme avec : Zara Djibrine") && t.contains("http://pfe.test/voeux")));
    }

    @Test
    void precisLEntrepriseQuandLeSujetChange() {
        envoi.envoyerAvisEtudiant(new AvisEtudiant("gl-002@insta.example", "Fatimé", "GL", Avis.CHANGE,
                "Logiciel de paie", "Nour Hissein", "Exemple Services SARL", null));
        verify(courriels).envoyerSecondaire(eq("gl-002@insta.example"),
                eq("Votre sujet de PFE a changé – Plateforme PFE INSTA"),
                argThat(t -> t.contains("a changé votre sujet")
                        && t.contains("Encadrant : Nour Hissein (Exemple Services SARL)")
                        && !t.contains("En binôme")));
    }

    @Test
    void previentLesGroupesSansSujetEtCeuxQuiPerdentLeLeur() {
        envoi.envoyerAvisEtudiant(new AvisEtudiant("gl-003@insta.example", "Ali", "GL", Avis.SANS_SUJET, null,
                null, null, null));
        verify(courriels).envoyerSecondaire(eq("gl-003@insta.example"),
                eq("Affectation des sujets : pas encore de sujet pour vous – Plateforme PFE INSTA"),
                argThat(t -> t.contains("aucun de vos vœux n'a pu vous être attribué") && !t.contains("Encadrant")));
        envoi.envoyerAvisEtudiant(new AvisEtudiant("gl-004@insta.example", "Zara", "GL", Avis.RETIRE,
                "Gestion de stock", "Hawa Ahmat", null, null));
        verify(courriels).envoyerSecondaire(eq("gl-004@insta.example"),
                eq("Votre sujet de PFE vous a été retiré – Plateforme PFE INSTA"),
                argThat(t -> t.contains("vous a retiré le sujet « Gestion de stock »") && !t.contains("Encadrant")));
        envoi.envoyerAvisEtudiant(new AvisEtudiant("gl-005@insta.example", "Hassan", "GL", Avis.ATTRIBUE,
                "Gestion de stock", "Hawa Ahmat", null, null));
        verify(courriels).envoyerSecondaire(eq("gl-005@insta.example"),
                eq("Un sujet de PFE vous a été attribué – Plateforme PFE INSTA"),
                argThat(t -> t.contains("vous a attribué un sujet")));
    }

    @Test
    void listeLesProjetsConfiesOuRetiresALEncadrant() {
        envoi.envoyerAvisEncadrant(new AvisEncadrant("moussa.idriss@insta.example", "Moussa", "GL", false,
                List.of(new ProjetConfie("Plateforme de covoiturage", "Issa Abakar et Zara Djibrine"),
                        new ProjetConfie("Gestion de stock", "Ali Saleh"))));
        verify(courriels).envoyerSecondaire(eq("moussa.idriss@insta.example"),
                eq("Projets de PFE qui vous sont confiés – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Vous encadrez ces projets de GL :")
                        && t.contains("- « Plateforme de covoiturage » : Issa Abakar et Zara Djibrine\n"
                                + "- « Gestion de stock » : Ali Saleh")
                        && t.contains("http://pfe.test")));
        envoi.envoyerAvisEncadrant(new AvisEncadrant("hawa.ahmat@insta.example", "Hawa", "GL", false,
                List.of(new ProjetConfie("Gestion de stock", "Ali Saleh"))));
        verify(courriels).envoyerSecondaire(eq("hawa.ahmat@insta.example"),
                eq("Projet de PFE qui vous est confié – Plateforme PFE INSTA"),
                argThat(t -> t.contains("Vous encadrez ce projet de GL :")));
        envoi.envoyerAvisEncadrant(new AvisEncadrant("n.hissein@entreprise.example", "Nour", "GL", true,
                List.of(new ProjetConfie("Logiciel de paie", "Ali Saleh"))));
        verify(courriels).envoyerSecondaire(eq("n.hissein@entreprise.example"),
                eq("Projet de PFE retiré – Plateforme PFE INSTA"),
                argThat(t -> t.contains("a retiré ce projet de ceux que vous encadrez")));
    }
}
