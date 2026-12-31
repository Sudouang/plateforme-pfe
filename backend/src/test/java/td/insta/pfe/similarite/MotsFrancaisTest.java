package td.insta.pfe.similarite;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import td.insta.pfe.similarite.MotsFrancais.Mot;

class MotsFrancaisTest {

    @ParameterizedTest
    @CsvSource({ "réseau, réseaux", "hôpital, hôpitaux", "capteur, capteurs", "salle, salles", "détecter, détection",
            "réserver, réservations", "connecté, connectée", "tableau, tableaux", "œuvre, OEUVRES" })
    void deuxFormesDUnMotOntLaMemeRacine(String une, String autre) {
        assertThat(racines(une)).hasSize(1).isEqualTo(racines(autre));
    }

    @ParameterizedTest
    @CsvSource({ "note, notion", "port, porte", "réseau, réserve", "gare, garage", "accès, accession" })
    void deuxMotsDifferentsLeRestent(String un, String autre) {
        assertThat(racines(un)).isNotEqualTo(racines(autre));
    }

    @Test
    void lesMotsVidesLesLettresIsoleesEtLesNombresSontRetires() {
        assertThat(MotsFrancais.lire("L’étude, en 2025, d'un réseau et de ses 3 antennes : c'est l'IA !"))
                .extracting(Mot::ecrit).containsExactly("etude", "reseau", "antennes", "ia");
    }

    @Test
    void unTexteAbsentOuVideNeDonneAucunMot() {
        assertThat(MotsFrancais.lire(null)).isEmpty();
        assertThat(MotsFrancais.lire(" … ")).isEmpty();
    }

    @Test
    void lesMotsCourantsDesProjetsSontReconnusSousToutesLeursFormes() {
        assertThat(racines("applications systèmes gérer utilisateurs")).allMatch(MotsFrancais::estCourant);
        assertThat(racines("forage bibliothèque")).noneMatch(MotsFrancais::estCourant);
    }

    private static List<String> racines(String texte) {
        return MotsFrancais.lire(texte).stream().map(Mot::racine).toList();
    }
}
