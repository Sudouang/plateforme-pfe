package td.insta.pfe.affectation;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Échanges de l'API d'affectation (US-23 à US-25). */
public final class AffectationDtos {

    private AffectationDtos() {
    }

    /**
     * État de l'affectation d'une filière, pour la liste des filières du responsable. Une fois
     * l'affectation lancée : {@code tauxPremierVoeu} (en %, parmi les groupes ayant classé des
     * sujets) et {@code etudiantsNonAffectes} (étudiants de la filière sans sujet, vœux ou non).
     */
    public record FiliereAffectation(Long filiereId, String code, String nom, LocalDate dateLimite,
            boolean voeuxClos, long groupesAvecVoeux, Instant lanceeLe, long affectes, long nonAffectes,
            Instant publieeLe, Integer tauxPremierVoeu, Long etudiantsNonAffectes) {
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
     * facultatif. {@code renoncerReprise} : l'étudiant prend un nouveau sujet au lieu de reprendre son projet
     * d'une année passée (US-80), facultatif.
     */
    public record DemandeAjustement(Long sujetId, Boolean forcer, Boolean renoncerReprise) {

        public boolean confirme() {
            return Boolean.TRUE.equals(forcer);
        }

        public boolean renonce() {
            return Boolean.TRUE.equals(renoncerReprise);
        }
    }

    /**
     * Sort d'un groupe : {@code ordre} de passage (du mieux classé au moins bien classé), moyenne
     * qui l'a classé, sujet obtenu et son rang dans les {@code nbVoeux} vœux du groupe (null s'il
     * n'y figure pas) ; sans sujet quand aucun vœu n'était libre. {@code manuel} : sujet choisi par
     * le responsable ; {@code depassement} : l'encadrant a plus de projets que sa capacité ;
     * {@code sansVoeux} : groupe qui n'avait rien classé, ajouté par le responsable (sa moyenne peut
     * manquer).
     */
    public record LigneAffectation(int ordre, Long groupeId, List<Etudiant> membres, BigDecimal moyenne,
            SujetAffecte sujet, Integer rangVoeu, int nbVoeux, boolean manuel, boolean depassement,
            boolean sansVoeux) {
    }

    /**
     * Étudiant seul ou binôme qui n'a classé aucun sujet et n'a pas encore de ligne dans le
     * résultat ; on lui attribue un sujet par l'un de ses membres ({@code etudiantId}).
     */
    public record SansVoeux(Long etudiantId, List<Etudiant> membres) {
    }

    /**
     * US-80 : étudiant sans groupe cette année, dont le projet d'une année passée ({@code titre}, {@code annee})
     * attend d'être repris. On peut aussi lui attribuer un nouveau sujet, en le confirmant.
     */
    public record AReprendre(Long etudiantId, List<Etudiant> membres, String titre, String annee) {
    }

    /**
     * Statistiques d'une affectation lancée (US-25). Sur les groupes ayant classé des sujets :
     * {@code parRang} (nombre ayant obtenu leur 1er, 2e… vœu), {@code horsVoeux} (sujet attribué
     * hors de leur liste), {@code sansSujet} et {@code tauxPremierVoeu} (en %). Sur les étudiants de
     * la filière : {@code etudiants} et {@code etudiantsAffectes} (pourvus d'un sujet,
     * y compris ceux qui reprennent un projet, US-80).
     */
    public record Statistiques(int groupesAvecVoeux, List<Integer> parRang, int horsVoeux, int sansSujet,
            Integer tauxPremierVoeu, int etudiants, int etudiantsAffectes) {
    }

    /** Dernier lancement : par qui, quand, la graine du tirage au sort et la durée du calcul. */
    public record Lancement(String lanceePar, Instant lanceeLe, long graine, long dureeMs) {
    }

    public record Publication(String publieePar, Instant publieeLe) {
    }

    /**
     * Affectation d'une filière. {@code moyennesManquantes} : étudiants ayant des vœux mais pas de
     * moyenne, qui empêchent le lancement ; {@code sansVoeux} : groupes qui n'ont classé aucun
     * sujet et pas encore de ligne ; {@code statistiques} : null tant que l'affectation n'est pas
     * lancée ; {@code binomesInterdits} : un étudiant seul peut recevoir un sujet prévu pour deux ;
     * {@code sujetsLibres} : ceux qu'on peut encore attribuer à la main ; {@code etudiantsRepris} : étudiants
     * qui reprennent un projet d'une année passée (US-80), hors de l'affectation ; {@code aReprendre} :
     * ceux dont le projet attend encore d'être repris.
     */
    public record ResultatAffectation(String annee, Long filiereId, String code, String nom, LocalDate dateLimite,
            boolean voeuxClos, int groupesAvecVoeux, List<Etudiant> moyennesManquantes, Lancement lancement,
            Publication publication, List<LigneAffectation> lignes, List<SansVoeux> sansVoeux,
            Statistiques statistiques, boolean binomesInterdits, List<SujetLibre> sujetsLibres, int etudiantsRepris,
            List<AReprendre> aReprendre) {
    }
}
