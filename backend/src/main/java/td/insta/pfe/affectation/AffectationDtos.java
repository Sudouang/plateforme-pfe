package td.insta.pfe.affectation;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Échanges de l'API d'affectation (US-23, US-24). */
public final class AffectationDtos {

    private AffectationDtos() {
    }

    /** État de l'affectation d'une filière, pour la liste des filières du responsable. */
    public record FiliereAffectation(Long filiereId, String code, String nom, LocalDate dateLimite,
            boolean voeuxClos, long groupesAvecVoeux, Instant lanceeLe, long affectes, long nonAffectes,
            Instant publieeLe) {
    }

    public record Filieres(String annee, List<FiliereAffectation> filieres) {
    }

    public record Etudiant(String nom, String matricule) {
    }

    public record SujetAffecte(Long id, String titre, Long encadrantId, String encadrant, String entreprise) {
    }

    /**
     * Sujet validé de la filière que personne n'a encore obtenu cette année : on peut l'attribuer
     * à la main (US-24). {@code placesRestantes} : null quand l'encadrant n'a pas de limite.
     */
    public record SujetLibre(Long id, String titre, int nbEtudiants, Long encadrantId, String encadrant,
            String entreprise, Integer placesRestantes) {
    }

    /**
     * Sujet choisi à la main (null pour retirer le sujet) ; {@code forcer} : dépasser la capacité,
     * facultatif.
     */
    public record DemandeAjustement(Long sujetId, Boolean forcer) {

        public boolean confirme() {
            return Boolean.TRUE.equals(forcer);
        }
    }

    /**
     * Sort d'un groupe : {@code ordre} de passage (du mieux classé au moins bien classé), moyenne
     * qui l'a classé, sujet obtenu et son rang dans les {@code nbVoeux} vœux du groupe (null s'il
     * n'y figure pas) ; sans sujet quand aucun vœu n'était libre. {@code manuel} : sujet choisi par
     * le responsable ; {@code depassement} : l'encadrant a plus de projets que sa capacité.
     */
    public record LigneAffectation(int ordre, Long groupeId, List<Etudiant> membres, BigDecimal moyenne,
            SujetAffecte sujet, Integer rangVoeu, int nbVoeux, boolean manuel, boolean depassement) {
    }

    /** Dernier lancement : par qui, quand, la graine du tirage au sort et la durée du calcul. */
    public record Lancement(String lanceePar, Instant lanceeLe, long graine, long dureeMs) {
    }

    public record Publication(String publieePar, Instant publieeLe) {
    }

    /**
     * Affectation d'une filière. {@code moyennesManquantes} : étudiants ayant des vœux mais pas de
     * moyenne, qui empêchent le lancement ; {@code sansVoeux} : étudiants qui n'ont classé aucun
     * sujet ; {@code binomesInterdits} : un étudiant seul peut recevoir un sujet prévu pour deux ;
     * {@code sujetsLibres} : ceux qu'on peut encore attribuer à la main.
     */
    public record ResultatAffectation(String annee, Long filiereId, String code, String nom, LocalDate dateLimite,
            boolean voeuxClos, int groupesAvecVoeux, List<Etudiant> moyennesManquantes, Lancement lancement,
            Publication publication, List<LigneAffectation> lignes, List<Etudiant> sansVoeux,
            boolean binomesInterdits, List<SujetLibre> sujetsLibres) {
    }
}
