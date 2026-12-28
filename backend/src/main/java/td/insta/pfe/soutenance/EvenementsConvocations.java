package td.insta.pfe.soutenance;

/** Événements de l'envoi des convocations (US-78). */
public final class EvenementsConvocations {

    private EvenementsConvocations() {
    }

    /**
     * Une personne est convoquée ou prévenue : sa notification dans l'application, créée une seule
     * fois. L'e-mail part ensuite, hors de la transaction, par {@link ExpediteurConvocations}.
     */
    public record ConvocationNotifiee(String email, String titre, String message) {
    }
}
