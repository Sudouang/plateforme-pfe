package td.insta.pfe.affectation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;

import td.insta.pfe.affectation.AlgorithmeAffectation.Candidat;
import td.insta.pfe.affectation.AlgorithmeAffectation.Choix;
import td.insta.pfe.affectation.AlgorithmeAffectation.Offre;

/** US-23 : par ordre de mérite, chaque groupe reçoit son meilleur vœu encore libre. */
class AlgorithmeAffectationTest {

    private static final long GRAINE = 42L;

    @Test
    void leMieuxClassePasseEnPremierEtObtientSonPremierVoeu() {
        List<Choix> choix = AlgorithmeAffectation.affecter(List.of(
                candidat(1, "11.00", 10, 20),
                candidat(2, "15.50", 10, 30),
                candidat(3, "13.25", 10, 20)), sansLimite(10, 20, 30), GRAINE);

        assertThat(choix).extracting(Choix::groupeId).containsExactly(2L, 3L, 1L);
        assertThat(choix).extracting(Choix::ordre).containsExactly(1, 2, 3);
        assertThat(choix).extracting(Choix::sujetId).containsExactly(10L, 20L, null);
        assertThat(choix).extracting(Choix::rangVoeu).containsExactly(1, 2, null);
    }

    @Test
    void laCapaciteDeLEncadrantLimiteSesSujets() {
        // L'enseignant 7 encadre les sujets 10, 11 et 12 mais n'a plus que deux places.
        Offre offre = new Offre(Set.of(10L, 11L, 12L, 13L), Map.of(10L, 7L, 11L, 7L, 12L, 7L), Map.of(7L, 2));
        List<Choix> choix = AlgorithmeAffectation.affecter(List.of(
                candidat(1, "16", 10),
                candidat(2, "15", 11),
                candidat(3, "14", 12, 13)), offre, GRAINE);

        assertThat(choix).extracting(Choix::sujetId).containsExactly(10L, 11L, 13L);
        assertThat(choix).extracting(Choix::rangVoeu).containsExactly(1, 1, 2);
    }

    @Test
    void unEncadrantSansPlaceOuUnSujetIndisponibleSontSautes() {
        // Sujet 10 : encadrant sans place ; sujet 11 : déjà attribué ailleurs (absent de l'offre).
        Offre offre = new Offre(Set.of(10L, 12L), Map.of(10L, 7L), Map.of(7L, 0));
        List<Choix> choix = AlgorithmeAffectation.affecter(List.of(candidat(1, "12", 10, 11, 12)), offre, GRAINE);

        assertThat(choix.getFirst().sujetId()).isEqualTo(12L);
        assertThat(choix.getFirst().rangVoeu()).isEqualTo(3);
    }

    @Test
    void lesExAequoSontDepartagesParUnTirageQueLaGraineRejoue() {
        List<Candidat> candidats = LongStream.rangeClosed(1, 20).mapToObj(g -> candidat(g, "12.5", 99)).toList();
        Offre offre = sansLimite(99);

        List<Choix> premier = AlgorithmeAffectation.affecter(candidats, offre, GRAINE);
        List<Choix> rejoue = AlgorithmeAffectation.affecter(candidats, offre, GRAINE);
        assertThat(rejoue).isEqualTo(premier);

        Set<Long> gagnants = new HashSet<>();
        for (long graine = 0; graine < 50; graine++) {
            gagnants.add(AlgorithmeAffectation.affecter(candidats, offre, graine).getFirst().groupeId());
        }
        // Le tirage ne favorise pas toujours le même groupe (ni le plus petit identifiant).
        assertThat(gagnants).hasSizeGreaterThan(5);
    }

    @Test
    void soixanteGroupesSontAffectesEnMoinsDeCinqSecondes() {
        List<Candidat> candidats = new ArrayList<>();
        for (long g = 1; g <= 60; g++) {
            candidats.add(candidat(g, String.valueOf(8 + g % 12), g % 40, (g + 7) % 40, (g + 13) % 40,
                    (g + 21) % 40, (g + 33) % 40));
        }
        Map<Long, Long> encadrants = new HashMap<>();
        LongStream.range(0, 40).forEach(s -> encadrants.put(s, s % 8));
        Map<Long, Integer> places = new HashMap<>();
        LongStream.range(0, 8).forEach(e -> places.put(e, 4));
        Offre offre = new Offre(new HashSet<>(encadrants.keySet()), encadrants, places);

        long debut = System.nanoTime();
        List<Choix> choix = AlgorithmeAffectation.affecter(candidats, offre, GRAINE);
        long ms = (System.nanoTime() - debut) / 1_000_000;

        assertThat(ms).isLessThan(5_000);
        assertThat(choix).hasSize(60);
        List<Long> attribues = choix.stream().map(Choix::sujetId).filter(s -> s != null).toList();
        assertThat(attribues).doesNotHaveDuplicates().hasSize(32);
        Map<Long, Long> parEncadrant = new HashMap<>();
        attribues.forEach(s -> parEncadrant.merge(encadrants.get(s), 1L, Long::sum));
        assertThat(parEncadrant.values()).allMatch(n -> n <= 4);
    }

    private static Candidat candidat(long groupe, String moyenne, long... voeux) {
        return new Candidat(groupe, new BigDecimal(moyenne), LongStream.of(voeux).boxed().toList());
    }

    private static Offre sansLimite(long... sujets) {
        return new Offre(new HashSet<>(LongStream.of(sujets).boxed().toList()), Map.of(), Map.of());
    }
}
