package td.insta.pfe.tableau;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.jalon.JalonDtos.JalonVue;

/**
 * « Dans N jours » sur le tableau de bord de l'étudiant (US-66) : le nombre de jours se compte en
 * jours calendaires à l'heure de N'Djamena (UTC+1), pas en tranches de 24 heures, et il change
 * exactement à minuit au Tchad, même si le serveur tourne en UTC.
 */
class EcheanceMinuitTest {

    private static final JalonVue RAPPORT = new JalonVue(1L, "Rapport intermédiaire",
            LocalDate.of(2027, 1, 22), false);

    private static long joursA(String instantUtc) {
        Clock horloge = Clock.fixed(Instant.parse(instantUtc), ZoneOffset.UTC);
        return TableauEtudiantService.echeance(RAPPORT, null, Fuseau.aujourdhui(horloge)).jours();
    }

    @Test
    void uneMinuteAvantMinuitAuTchadLaDateLimiteEstDemain() {
        // 22 h 59 UTC = 23 h 59 à N'Djamena, le 21 janvier.
        assertThat(joursA("2027-01-21T22:59:00Z")).isEqualTo(1);
    }

    @Test
    void uneMinuteApresMinuitAuTchadLaDateLimiteEstAujourdhui() {
        // 23 h 01 UTC = 0 h 01 à N'Djamena, le 22 janvier, alors qu'il est encore le 21 en UTC.
        assertThat(joursA("2027-01-21T23:01:00Z")).isEqualTo(0);
    }

    @Test
    void lesJoursSontCalendairesPasDesTranchesDeVingtQuatreHeures() {
        // 0 h 01 à N'Djamena le 21 : il reste presque 48 heures, mais c'est « demain ».
        assertThat(joursA("2027-01-20T23:01:00Z")).isEqualTo(1);
        // Le lendemain de la date limite, à 0 h 01 : « hier », donc en retard d'un jour.
        assertThat(joursA("2027-01-22T23:01:00Z")).isEqualTo(-1);
    }
}
