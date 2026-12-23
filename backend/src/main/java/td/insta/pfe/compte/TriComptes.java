package td.insta.pfe.compte;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Colonnes selon lesquelles la liste des comptes peut être triée (US-69). La liste est fermée : le
 * nom de la colonne reçu de l'URL n'est jamais passé tel quel à la base. L'identifiant sert toujours
 * de dernier critère, pour que la pagination reste stable quand deux comptes ont la même valeur.
 */
public enum TriComptes {

    NOM("nom", "prenom"),
    EMAIL("email"),
    ROLE("role", "nom", "prenom"),
    STATUT("actif", "nom", "prenom");

    private final String[] proprietes;

    TriComptes(String... proprietes) {
        this.proprietes = proprietes;
    }

    /** Le tri demandé, puis l'identifiant en ordre croissant. */
    public Sort ordre(Sort.Direction sens) {
        Sort premier = Sort.by(sens, proprietes[0]);
        Sort suivants = proprietes.length > 1
                ? Sort.by(Sort.Direction.ASC, Arrays.copyOfRange(proprietes, 1, proprietes.length))
                : Sort.unsorted();
        return premier.and(suivants).and(Sort.by(Sort.Direction.ASC, "id"));
    }

    /** Lit la colonne (« nom », « email », « role », « statut ») ; 400 pour une autre valeur. */
    public static TriComptes lire(String colonne) {
        if (colonne == null || colonne.isBlank()) {
            return NOM;
        }
        return Arrays.stream(values())
                .filter(t -> t.name().equalsIgnoreCase(colonne.trim()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Tri inconnu : « " + colonne + " ». Colonnes possibles : " + Arrays.stream(values())
                                .map(t -> t.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", "))
                                + "."));
    }

    /** Lit le sens (« asc » ou « desc ») ; 400 pour une autre valeur. */
    public static Sort.Direction sens(String sens) {
        if (sens == null || sens.isBlank()) {
            return Sort.Direction.ASC;
        }
        return Sort.Direction.fromOptionalString(sens.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Sens de tri inconnu : « " + sens + " ». Valeurs possibles : asc, desc."));
    }
}
