package td.insta.pfe.soutenance;

import static ai.timefold.solver.core.api.score.stream.ConstraintCollectors.toList;

import ai.timefold.solver.core.api.score.HardMediumSoftScore;
import ai.timefold.solver.core.api.score.stream.Constraint;
import ai.timefold.solver.core.api.score.stream.ConstraintFactory;
import ai.timefold.solver.core.api.score.stream.ConstraintProvider;
import ai.timefold.solver.core.api.score.stream.Joiners;
import ai.timefold.solver.core.api.score.stream.bi.BiConstraintStream;
import ai.timefold.solver.core.api.score.stream.uni.UniConstraintStream;
import java.util.List;
import td.insta.pfe.soutenance.ScoreSouple.Engagement;

/**
 * Contraintes du planning pour Timefold (US-42, cahier des charges 6.3). Les contraintes dures
 * C-01 à C-06 reprennent celles de {@link VerificateurContraintes} ; les contraintes souples C-07 à
 * C-10 appellent les fonctions de {@link ScoreSouple}, pour que glouton et solveur soient notés de la
 * même façon. C-01 et C-06 tiennent par construction : l'encadrant interne est fixé, et chaque
 * projet est une seule soutenance.
 */
public class ContraintesPlanning implements ConstraintProvider {

    // Timefold n'accepte pas les accents dans le nom d'une contrainte.

    @Override
    public Constraint[] defineConstraints(ConstraintFactory usine) {
        return new Constraint[] {
            examinateurManquant(usine), membreEnDouble(usine), membreIndisponible(usine),
            membrePrisAilleurs(usine), membreEnDeuxEndroits(usine), sallePriseAilleurs(usine),
            salleEnDouble(usine), soutenanceNonPlacee(usine), equilibre(usine), trous(usine),
            specialite(usine), changementsDeSalle(usine)
        };
    }

    private static UniConstraintStream<SoutenanceSolveur> placees(ConstraintFactory usine) {
        return usine.forEachIncludingUnassigned(SoutenanceSolveur.class).filter(SoutenanceSolveur::placee);
    }

    Constraint examinateurManquant(ConstraintFactory usine) {
        return placees(usine).filter(SoutenanceSolveur::sansExaminateur)
                .penalize(HardMediumSoftScore.ONE_HARD).asConstraint("C-01 examinateur manquant");
    }

    Constraint membreEnDouble(ConstraintFactory usine) {
        return placees(usine).filter(s -> s.doublons() > 0)
                .penalize(HardMediumSoftScore.ONE_HARD, SoutenanceSolveur::doublons)
                .asConstraint("C-02 membres distincts");
    }

    Constraint membreIndisponible(ConstraintFactory usine) {
        return placees(usine).filter(s -> s.indisponibles() > 0)
                .penalize(HardMediumSoftScore.ONE_HARD, SoutenanceSolveur::indisponibles)
                .asConstraint("C-05 disponibilite");
    }

    Constraint membrePrisAilleurs(ConstraintFactory usine) {
        return placees(usine).filter(s -> s.prisAilleurs() > 0)
                .penalize(HardMediumSoftScore.ONE_HARD, SoutenanceSolveur::prisAilleurs)
                .asConstraint("C-03 jure pris dans une autre filiere");
    }

    Constraint membreEnDeuxEndroits(ConstraintFactory usine) {
        return placees(usine)
                .join(placees(usine), Joiners.equal(SoutenanceSolveur::getCreneau),
                        Joiners.lessThan(SoutenanceSolveur::getId))
                .filter((a, b) -> a.communs(b) > 0)
                .penalize(HardMediumSoftScore.ONE_HARD, SoutenanceSolveur::communs)
                .asConstraint("C-03 jure dans deux soutenances");
    }

    Constraint sallePriseAilleurs(ConstraintFactory usine) {
        return placees(usine).filter(SoutenanceSolveur::sallePriseAilleurs)
                .penalize(HardMediumSoftScore.ONE_HARD).asConstraint("C-04 salle prise dans une autre filiere");
    }

    Constraint salleEnDouble(ConstraintFactory usine) {
        return placees(usine)
                .join(placees(usine), Joiners.equal(SoutenanceSolveur::getCreneau),
                        Joiners.equal(SoutenanceSolveur::getSalle), Joiners.lessThan(SoutenanceSolveur::getId))
                .penalize(HardMediumSoftScore.ONE_HARD).asConstraint("C-04 salle en double");
    }

    Constraint soutenanceNonPlacee(ConstraintFactory usine) {
        return usine.forEachIncludingUnassigned(SoutenanceSolveur.class).filter(s -> !s.placee())
                .penalize(HardMediumSoftScore.ONE_MEDIUM).asConstraint("Soutenance non placee");
    }

    /** Les jurys de chaque personne dans ce planning. */
    private static BiConstraintStream<JureSolveur, List<Engagement>> sieges(ConstraintFactory usine) {
        return placees(usine).flatten(SoutenanceSolveur::membres)
                .groupBy((s, jure) -> jure, toList((s, jure) -> s.engagement()));
    }

    Constraint equilibre(ConstraintFactory usine) {
        return sieges(usine)
                .penalize(HardMediumSoftScore.ONE_SOFT, (jure, jurys) -> jure.poids().equilibre()
                        * ScoreSouple.equilibre(jure.ailleurs().size(), jurys.size()))
                .asConstraint("C-07 equilibre des jurys");
    }

    /**
     * Seule contrainte souple qui peut être négative : un jury qui comble le trou laissé par une autre
     * filière améliore la journée de l'enseignant ({@code impact} accepte les deux signes).
     */
    Constraint trous(ConstraintFactory usine) {
        return sieges(usine)
                .impact(HardMediumSoftScore.ONE_SOFT, (jure, jurys) -> -jure.poids().trous()
                        * ScoreSouple.trousAjoutes(jure.ailleurs(), jurys, jure.journee()))
                .asConstraint("C-08 trous");
    }

    Constraint specialite(ConstraintFactory usine) {
        return placees(usine)
                .penalize(HardMediumSoftScore.ONE_SOFT, s -> s.donnees().poids().specialite() * s.horsDomaine())
                .asConstraint("C-09 specialite");
    }

    Constraint changementsDeSalle(ConstraintFactory usine) {
        return sieges(usine)
                .penalize(HardMediumSoftScore.ONE_SOFT, (jure, jurys) -> jure.poids().salles()
                        * ScoreSouple.changementsAjoutes(jure.ailleurs(), jurys))
                .asConstraint("C-10 changements de salle");
    }
}
