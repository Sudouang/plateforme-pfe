package td.insta.pfe.annee;

import java.util.List;

import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Toutes les adresses de l'API qui écrivent, « PUT /api/voeux », pour les tests de classement (US-54, US-55). */
public final class AdressesQuiEcrivent {

    private AdressesQuiEcrivent() {
    }

    public static List<String> de(RequestMappingHandlerMapping adresses) {
        return adresses.getHandlerMethods().keySet().stream()
                .filter(i -> i.getMethodsCondition().getMethods().stream().anyMatch(m -> m != RequestMethod.GET))
                .flatMap(i -> i.getMethodsCondition().getMethods().stream()
                        .flatMap(m -> i.getPatternValues().stream().map(a -> m + " " + a)))
                .sorted().toList();
    }
}
