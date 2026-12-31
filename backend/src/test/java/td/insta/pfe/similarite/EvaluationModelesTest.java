package td.insta.pfe.similarite;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import td.insta.pfe.modele.ModeleLangue;
import td.insta.pfe.similarite.PairesEvaluees.Bilan;
import td.insta.pfe.similarite.PairesEvaluees.Paire;

/**
 * Les modèles de langue sur les 80 paires de l'US-57 (US-56), avec les règles de
 * {@code src/test/resources/recommandation/LISEZMOI.md}. Lancé à la main : la CI n'a pas les modèles.
 *
 * <pre>./mvnw test -Dtest=EvaluationModelesTest -Dmodeles=../modeles -Dmoitie=1</pre>
 */
@EnabledIfSystemProperty(named = "modeles", matches = ".+")
class EvaluationModelesTest {

    /** Longueurs et préfixes demandés par les auteurs. */
    enum Modele {
        E5_SMALL("e5-small", 512, "query: "), E5_SMALL_REDUIT("e5-small-reduit", 512, "query: "),
        MINILM_REDUIT("minilm-reduit", 128, "");

        private final String nom;
        private final int longueurMax;
        private final String prefixe;

        Modele(String nom, int longueurMax, String prefixe) {
            this.nom = nom;
            this.longueurMax = longueurMax;
            this.prefixe = prefixe;
        }
    }

    /** Seuils en millièmes, choisis sur la première moitié avant d'ouvrir la seconde. */
    private static final Map<Modele, Integer> SEUILS = Map.of(Modele.E5_SMALL, 893, Modele.E5_SMALL_REDUIT, 888,
            Modele.MINILM_REDUIT, 534);

    @ParameterizedTest
    @EnumSource
    void evaluer(Modele modele) throws IOException {
        int moitie = Integer.getInteger("moitie", 1);
        assertThat(moitie == 1 || SEUILS.containsKey(modele)).as("seuil choisi avant la seconde moitié").isTrue();
        try (ModeleLangue langue = ModeleLangue.ouvrir(Path.of(System.getProperty("modeles"), modele.nom),
                modele.longueurMax)) {
            List<Paire> paires = PairesEvaluees.moitie(moitie, references -> indexer(references, langue, modele));
            int seuil = moitie == 1 ? meilleurSeuil(paires) : SEUILS.get(modele);
            Bilan b = auSeuil(paires, seuil);
            List<String> lignes = new ArrayList<>();
            lignes.add(String.format(Locale.ROOT, "# %s, moitié %d, seuil %.1f %% : %s, précision %.3f, rappel %.3f, F1 %.3f",
                    modele.nom, moitie, seuil / 10.0, b, b.precision(), b.rappel(), b.f1()));
            paires.stream().sorted(Comparator.comparingDouble(Paire::score).reversed())
                    .forEach(p -> lignes.add(String.format(Locale.ROOT, "%d;%s;%s;%.4f", p.numero(), p.origine(),
                            p.tropProches() ? "oui" : "non", p.score())));
            Files.write(Path.of("target", "paires-" + modele.nom + "-" + moitie + ".csv"), lignes);
            System.out.println(lignes.getFirst());
        }
    }

    private static MesureSimilarite.Index indexer(List<TexteSujet> references, ModeleLangue langue, Modele modele) {
        List<Lu> lus = references.stream().map(t -> new Lu(t, lire(t, langue, modele))).toList();
        return sujet -> {
            float[] vecteur = lire(sujet, langue, modele);
            return lus.stream().filter(l -> !l.texte().cle().equals(sujet.cle()))
                    .map(l -> new Ressemblance(l.texte(), ModeleLangue.cosinus(vecteur, l.vecteur()), List.of()))
                    .toList();
        };
    }

    private record Lu(TexteSujet texte, float[] vecteur) {
    }

    private static float[] lire(TexteSujet t, ModeleLangue langue, Modele modele) {
        return langue.lire(modele.prefixe + t.titre() + ". " + t.description() + " " + t.objectifs());
    }

    /** Le meilleur F1 ; le plus bas à égalité. */
    private static int meilleurSeuil(List<Paire> paires) {
        int meilleur = 1;
        for (int seuil = 2; seuil < 1000; seuil++) {
            if (auSeuil(paires, seuil).f1() > auSeuil(paires, meilleur).f1()) {
                meilleur = seuil;
            }
        }
        return meilleur;
    }

    private static Bilan auSeuil(List<Paire> paires, int milliemes) {
        return Bilan.de(paires, p -> p.score() >= milliemes / 1000.0);
    }
}
