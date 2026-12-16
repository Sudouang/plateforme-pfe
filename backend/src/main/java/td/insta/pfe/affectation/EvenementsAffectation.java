package td.insta.pfe.affectation;

import java.util.List;

/** Avis envoyés par e-mail après validation, quand l'affectation est publiée ou ajustée (US-24). */
public final class EvenementsAffectation {

    private EvenementsAffectation() {
    }

    /**
     * Ce qui arrive au groupe : publication avec ou sans sujet, puis, une fois publiée, un sujet
     * attribué, changé ou retiré par le responsable.
     */
    public enum Avis {
        PUBLIE, SANS_SUJET, ATTRIBUE, CHANGE, RETIRE
    }

    /** Pour un étudiant ; {@code sujet} est l'ancien quand il est retiré, null sans sujet. */
    public record AvisEtudiant(String email, String prenom, String filiere, Avis avis, String sujet,
            String encadrant, String entreprise, String camarade) {
    }

    public record ProjetConfie(String titre, String etudiants) {
    }

    /** Pour un encadrant : projets qui lui sont confiés ou, si {@code retrait}, retirés. */
    public record AvisEncadrant(String email, String prenom, String filiere, boolean retrait,
            List<ProjetConfie> projets) {
    }
}
