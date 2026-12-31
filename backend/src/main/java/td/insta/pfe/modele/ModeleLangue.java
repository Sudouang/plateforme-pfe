package td.insta.pfe.modele;

import java.io.IOException;
import java.nio.LongBuffer;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import ai.djl.huggingface.tokenizers.Encoding;
import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

/**
 * Un modèle de langue déjà entraîné, lu sur le disque (US-56). Il change un texte en une liste de nombres, son
 * « vecteur » ; deux textes de sens proche ont des vecteurs proches. Tout est calculé ici, sans réseau.
 *
 * <p>Le dossier contient {@code model.onnx} et {@code tokenizer.json}, installés par
 * {@code infra/modeles/installer.sh}.
 */
public final class ModeleLangue implements AutoCloseable {

    private static final int FILS = 2;

    /**
     * ONNX Runtime envoie par défaut des données techniques à Microsoft (docs/Privacy.md de sa version 1.32.0).
     * Seule cette variable, lue avant son ouverture, arrête tout.
     */
    static final String SANS_TELEMETRIE = "ORT_DISABLE_TELEMETRY";

    private final OrtEnvironment environnement = OrtEnvironment.getEnvironment();
    private final HuggingFaceTokenizer decoupeur;
    private final OrtSession session;
    private final Set<String> entrees;

    private ModeleLangue(HuggingFaceTokenizer decoupeur, Path modele) throws OrtException {
        this.decoupeur = decoupeur;
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(FILS);
            // Sans cela, les fils tournent à vide entre deux textes et prennent du temps au reste du backend.
            options.addConfigEntry("session.intra_op.allow_spinning", "0");
            this.session = environnement.createSession(modele.toString(), options);
        }
        this.entrees = session.getInputNames();
    }

    /** @param longueurMax nombre de morceaux de mots lus par le modèle ; la suite du texte est ignorée */
    public static ModeleLangue ouvrir(Path dossier, int longueurMax) throws IOException {
        exigerSansTelemetrie(System.getenv(SANS_TELEMETRIE));
        HuggingFaceTokenizer decoupeur = HuggingFaceTokenizer.builder()
                .optTokenizerPath(dossier.resolve("tokenizer.json")).optAddSpecialTokens(true).optTruncation(true)
                .optMaxLength(longueurMax).optPadding(false).build();
        try {
            return new ModeleLangue(decoupeur, dossier.resolve("model.onnx"));
        } catch (OrtException e) {
            decoupeur.close();
            throw new IOException("Modèle de langue illisible : " + dossier, e);
        }
    }

    /** Rien ne doit sortir de l'ordinateur : sans la variable, le modèle reste fermé. */
    static void exigerSansTelemetrie(String valeur) throws IOException {
        if (!"1".equals(valeur)) {
            throw new IOException("Modèle de langue refusé : définir " + SANS_TELEMETRIE + "=1 avant de démarrer.");
        }
    }

    /** Le vecteur d'un texte, de longueur 1 : la moyenne des vecteurs de ses morceaux de mots. */
    public float[] lire(String texte) {
        Encoding morceaux = decoupeur.encode(texte);
        Map<String, long[]> valeurs = Map.of("input_ids", morceaux.getIds(), "attention_mask",
                morceaux.getAttentionMask(), "token_type_ids", morceaux.getTypeIds());
        Map<String, OnnxTensor> tenseurs = new HashMap<>();
        try {
            for (String entree : entrees) {
                long[] v = valeurs.get(entree);
                tenseurs.put(entree, OnnxTensor.createTensor(environnement, LongBuffer.wrap(v),
                        new long[] { 1, v.length }));
            }
            try (OrtSession.Result resultat = session.run(tenseurs)) {
                return moyenne(((float[][][]) resultat.get(0).getValue())[0]);
            }
        } catch (OrtException e) {
            throw new IllegalStateException("Le modèle de langue n'a pas pu lire un texte.", e);
        } finally {
            tenseurs.values().forEach(OnnxTensor::close);
        }
    }

    /** Le nombre de morceaux de mots lus, coupure comprise. */
    public int morceaux(String texte) {
        return decoupeur.encode(texte).getIds().length;
    }

    /** De -1 à 1 : le cosinus de l'angle entre deux vecteurs de longueur 1. */
    public static double cosinus(float[] a, float[] b) {
        double somme = 0;
        for (int i = 0; i < a.length; i++) {
            somme += (double) a[i] * b[i];
        }
        return somme;
    }

    /** Un seul texte à la fois, donc aucun morceau de remplissage à écarter. */
    private static float[] moyenne(float[][] vecteurs) {
        float[] somme = new float[vecteurs[0].length];
        for (float[] v : vecteurs) {
            for (int i = 0; i < somme.length; i++) {
                somme[i] += v[i];
            }
        }
        double longueur = Math.sqrt(cosinus(somme, somme));
        for (int i = 0; i < somme.length; i++) {
            somme[i] /= (float) longueur;
        }
        return somme;
    }

    @Override
    public void close() {
        decoupeur.close();
        try {
            session.close();
        } catch (OrtException e) {
            throw new IllegalStateException("Le modèle de langue n'a pas pu être fermé.", e);
        }
    }
}
