package td.insta.pfe.similarite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Le calcul seul, sur des exemples qui ne font pas partie des 80 paires d'évaluation (US-57). */
class MotsPonderesTest {

    private static final TexteSujet SERRE = new TexteSujet("sujet:1", "Serre connectée pour les tomates",
            "Mesurer l'humidité du sol et la température de la serre, puis déclencher l'arrosage.",
            "Choisir les capteurs, programmer la carte, afficher les mesures sur un téléphone.");
    private static final TexteSujet SERRE_REFORMULEE = new TexteSujet("sujet:2", "Une serre à tomates connectée",
            "Des capteurs relèvent la température et l'humidité ; l'arrosage de la serre se déclenche seul.",
            "Programmer une carte et montrer les mesures au maraîcher.");
    private static final TexteSujet PAIE = new TexteSujet("sujet:3", "Calcul de la paie du personnel",
            "Calculer les salaires, les primes et les retenues, puis éditer les bulletins.",
            "Modéliser les règles de paie et imprimer les bulletins.");

    private final MesureSimilarite mesure = new MotsPonderes();

    @Test
    void uneCopieExacteVautUnEtDeuxSujetsSansMotCommunValentZero() {
        TexteSujet copie = new TexteSujet("sujet:9", SERRE.titre(), SERRE.description(), SERRE.objectifs());
        List<Ressemblance> r = mesure.indexer(List.of(PAIE, SERRE)).comparer(copie);
        assertThat(r).extracting(Ressemblance::reference).containsExactly(SERRE, PAIE);
        assertThat(r.getFirst().score()).isCloseTo(1, within(1e-9)).isLessThanOrEqualTo(1);
        assertThat(r.getLast().score()).isZero();
        assertThat(r.getLast().motsCommuns()).isEmpty();
    }

    @Test
    void uneReformulationPasseAvantUnAutreSujetEtMontreLesMotsCommuns() {
        List<Ressemblance> r = mesure.indexer(List.of(PAIE, SERRE)).comparer(SERRE_REFORMULEE);
        assertThat(r.getFirst().reference()).isEqualTo(SERRE);
        assertThat(r.getFirst().score()).isGreaterThan(0.5);
        assertThat(r.getFirst().motsCommuns()).hasSize(5).contains("serre", "tomates");
    }

    @Test
    void lesAccentsLesMajusculesEtLesPlurielsNeChangentRien() {
        TexteSujet autrement = new TexteSujet("sujet:9", "SERRES CONNECTEES POUR LA TOMATE", SERRE.description(),
                SERRE.objectifs());
        assertThat(score(SERRE, autrement, List.of())).isCloseTo(1, within(1e-9));
    }

    @Test
    void lesMotsCourantsNeSuffisentPasARapprocherDeuxSujets() {
        TexteSujet a = new TexteSujet("a", "Application web de gestion du bétail", "Concevoir un système de gestion.",
                "Réaliser une application web.");
        TexteSujet b = new TexteSujet("b", "Application web de gestion du courrier", "Concevoir un système de gestion.",
                "Réaliser une application web.");
        assertThat(score(a, b, List.of())).isLessThan(0.5);
    }

    @Test
    void leTitreCompteDavantageQueLeTexte() {
        TexteSujet reference = new TexteSujet("r", "Forage solaire", "Pomper l'eau du village.", "Dimensionner.");
        TexteSujet memeTitre = new TexteSujet("t", "Forage solaire", "Arroser un jardin.", "Chiffrer.");
        TexteSujet memeTexte = new TexteSujet("x", "Jardin fleuri", "Un forage solaire.", "Chiffrer.");
        assertThat(score(memeTitre, reference, List.of())).isGreaterThan(score(memeTexte, reference, List.of()));
    }

    @Test
    void unSujetNEstJamaisCompareALuiMeme() {
        assertThat(mesure.indexer(List.of(SERRE, PAIE)).comparer(SERRE)).extracting(Ressemblance::reference)
                .containsExactly(PAIE);
        assertThat(mesure.indexer(List.of(SERRE)).comparer(SERRE)).isEmpty();
    }

    @Test
    void sansReferenceOuSansMotUtileIlNYAPasDErreur() {
        assertThat(mesure.indexer(List.of()).comparer(SERRE)).isEmpty();
        TexteSujet vide = new TexteSujet("v", "Le la les", "…", null);
        assertThat(score(vide, SERRE, List.of())).isZero();
        assertThat(score(SERRE, vide, List.of())).isZero();
        assertThat(score(new TexteSujet("c", "Paie", "", ""), PAIE, List.of())).isBetween(0.1, 0.9);
    }

    @Test
    void leScoreEstLeMemeDansLesDeuxSens() {
        List<TexteSujet> references = List.of(SERRE, SERRE_REFORMULEE, PAIE);
        MesureSimilarite.Index index = mesure.indexer(references);
        assertThat(index.comparer(SERRE).getFirst().score())
                .isCloseTo(index.comparer(SERRE_REFORMULEE).getFirst().score(), within(1e-9));
    }

    /** Un même seuil doit servir quand la base est presque vide comme quand elle est pleine. */
    @ParameterizedTest
    @ValueSource(ints = { 1, 5, 20, 200 })
    void leScoreBougePeuQuandLaBaseSeRemplit(int sujetsPasses) {
        List<TexteSujet> autres = CorpusEssai.sujets(sujetsPasses - 1);
        assertThat(score(SERRE_REFORMULEE, SERRE, autres)).isCloseTo(score(SERRE_REFORMULEE, SERRE, List.of()),
                within(0.05));
        assertThat(score(PAIE, SERRE, autres)).isLessThan(0.05);
    }

    private double score(TexteSujet sujet, TexteSujet reference, List<TexteSujet> autres) {
        List<TexteSujet> references = new ArrayList<>(autres);
        references.add(reference);
        return mesure.indexer(references).comparer(sujet).stream().filter(r -> r.reference().equals(reference))
                .findFirst().orElseThrow().score();
    }
}
