package td.insta.pfe.affectation;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Échanges de l'API d'affectation (US-23). */
public final class AffectationDtos {

    private AffectationDtos() {
    }

    /** État de l'affectation d'une filière, pour la liste des filières du responsable. */
    public record FiliereAffectation(Long filiereId, String code, String nom, LocalDate dateLimite,
            boolean voeuxClos, long groupesAvecVoeux, Instant lanceeLe, long affectes, long nonAffectes) {
    }

    public record Filieres(String annee, List<FiliereAffectation> filieres) {
    }

    public record Etudiant(String nom, String matricule) {
    }

    public record SujetAffecte(Long id, String titre, String encadrant, String entreprise) {
    }

    /**
     * Sort d'un groupe : {@code ordre} de passage (du mieux classé au moins bien classé), moyenne
     * qui l'a classé, sujet obtenu et son rang dans les {@code nbVoeux} vœux du groupe ; sans sujet
     * quand aucun vœu n'était libre.
     */
    public record LigneAffectation(int ordre, Long groupeId, List<Etudiant> membres, BigDecimal moyenne,
            SujetAffecte sujet, Integer rangVoeu, int nbVoeux) {
    }

    /** Dernier lancement : par qui, quand, la graine du tirage au sort et la durée du calcul. */
    public record Lancement(String lanceePar, Instant lanceeLe, long graine, long dureeMs) {
    }

    /**
     * Affectation d'une filière. {@code moyennesManquantes} : étudiants ayant des vœux mais pas de
     * moyenne, qui empêchent le lancement ; {@code sansVoeux} : étudiants qui n'ont classé aucun sujet.
     */
    public record ResultatAffectation(String annee, Long filiereId, String code, String nom, LocalDate dateLimite,
            boolean voeuxClos, int groupesAvecVoeux, List<Etudiant> moyennesManquantes, Lancement lancement,
            List<LigneAffectation> lignes, List<Etudiant> sansVoeux) {
    }
}
