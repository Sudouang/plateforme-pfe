package td.insta.pfe.reunion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import td.insta.pfe.commun.Fuseau;

/**
 * Retard d'une tâche de réunion (US-30, règle vérifiée pour l'US-68) : une tâche est en retard si
 * elle n'est pas faite et que son échéance est passée, en jours calendaires à N'Djamena (UTC+1).
 * L'échéance du jour n'est pas un retard ; une tâche faite ou sans échéance ne l'est jamais.
 */
class TacheEnRetardTest {

    private static final LocalDate ECHEANCE = LocalDate.of(2027, 1, 22);

    private static TacheReunion tache(LocalDate echeance) {
        return new TacheReunion(null, 1, "Installer le banc de test", echeance);
    }

    private static boolean enRetardA(TacheReunion t, String instantUtc) {
        Clock horloge = Clock.fixed(Instant.parse(instantUtc), ZoneOffset.UTC);
        return t.isEnRetard(Fuseau.aujourdhui(horloge));
    }

    @Test
    void uneTacheDontLEcheanceEstAujourdhuiNEstPasEnRetard() {
        assertThat(tache(ECHEANCE).isEnRetard(ECHEANCE)).isFalse();
        assertThat(tache(ECHEANCE).isEnRetard(ECHEANCE.minusDays(1))).isFalse();
    }

    @Test
    void uneTacheAFaireEstEnRetardDesLeLendemainDeSonEcheance() {
        assertThat(tache(ECHEANCE).isEnRetard(ECHEANCE.plusDays(1))).isTrue();
    }

    @Test
    void uneTacheFaiteNEstJamaisEnRetard() {
        TacheReunion t = tache(ECHEANCE);
        t.marquer(true, null);
        assertThat(t.isEnRetard(ECHEANCE.plusDays(30))).isFalse();
    }

    @Test
    void uneTacheSansEcheanceNEstJamaisEnRetard() {
        assertThat(tache(null).isEnRetard(ECHEANCE.plusDays(30))).isFalse();
    }

    @Test
    void leRetardCommenceAMinuitAuTchadPasAMinuitUtc() {
        TacheReunion t = tache(ECHEANCE);
        // 22 h 59 UTC le 22 = 23 h 59 à N'Djamena, le jour même de l'échéance.
        assertThat(enRetardA(t, "2027-01-22T22:59:00Z")).isFalse();
        // 23 h 01 UTC le 22 = 0 h 01 à N'Djamena le 23, alors qu'il est encore le 22 en UTC.
        assertThat(enRetardA(t, "2027-01-22T23:01:00Z")).isTrue();
    }
}
