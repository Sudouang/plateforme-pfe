package td.insta.pfe.profil;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;

/** US-74 : suggestions tirées des domaines des sujets et refus pour un rôle sans spécialités. */
class SpecialitesServiceTest {

    private final SpecialiteRepository specialites = mock(SpecialiteRepository.class);
    private final SujetRepository sujets = mock(SujetRepository.class);
    private final SpecialitesService service = new SpecialitesService(specialites, sujets);

    @Test
    void lesSuggestionsRegroupentLesDomainesAuxMajusculesEtAccentsPres() {
        when(sujets.domaines()).thenReturn(Arrays.asList("Génie logiciel", "Reseaux", "réseaux ", "Réseaux", "  ",
                null, "Énergie  solaire"));

        assertThat(service.suggestions()).containsExactly("Énergie solaire", "Génie logiciel", "Reseaux");
    }

    @Test
    void unAdministrateurNePeutPasEnregistrerDeSpecialites() {
        Utilisateur admin = new Utilisateur("Essai", "Admin", "admin@insta.example", "x", Role.ADMINISTRATEUR);

        assertThatThrownBy(() -> service.remplacer(admin, List.of("Réseaux")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Seuls les enseignants et les responsables");
        verifyNoInteractions(specialites);
    }
}
