package td.insta.pfe.statistique;

import java.util.List;

/** Tableau de bord statistique de la campagne de PFE (US-36). */
public final class StatistiquesDtos {

    private StatistiquesDtos() {
    }

    /**
     * Taux d'affectation : « affectes » étudiants sur « etudiants » inscrits dans la filière font
     * partie d'un groupe pourvu d'un projet (affectation publiée), soit « pourcentage » (arrondi, null
     * sans étudiant) ; « projets » compte ces projets.
     */
    public record TauxAffectation(int etudiants, int affectes, Integer pourcentage, int projets) {
    }

    /**
     * Sujets de l'année qui visent la filière, hors brouillons : « valides » est l'offre du catalogue
     * (validés, affectés ou non retenus) ; « pourvus » ceux de l'offre qu'un projet a retenus.
     */
    public record EtatSujets(int soumis, int valides, int refuses, int pourvus) {
    }

    /**
     * Offre et demande d'un domaine : « sujets » validés proposés à la filière, « voeux » reçus de ses
     * groupes, tous rangs confondus, dont « premiersVoeux » au rang 1.
     */
    public record Domaine(String nom, int sujets, int voeux, int premiersVoeux) {
    }

    /**
     * Charge d'un encadrant d'un projet de la filière : « projetsFiliere » dans la filière,
     * « projets » de l'année toutes filières, face à sa « capacite » d'encadrement (null pour un
     * encadrant externe) ; « depassement » quand il en suit plus que sa capacité.
     */
    public record Charge(Long encadrantId, String nom, boolean externe, int projetsFiliere, int projets,
            Integer capacite, boolean depassement) {
    }

    public record StatistiquesFiliere(Long id, String code, String nom, TauxAffectation affectation,
            EtatSujets sujets, List<Domaine> domaines, List<Charge> charges) {
    }

    public record Statistiques(String annee, List<StatistiquesFiliere> filieres) {
    }
}
