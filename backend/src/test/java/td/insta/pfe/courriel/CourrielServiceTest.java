package td.insta.pfe.courriel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/** US-33 : les avis secondaires ne partent que si le destinataire les accepte ; les importants toujours. */
class CourrielServiceTest {

    private final JavaMailSender expediteur = mock(JavaMailSender.class);
    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final CourrielService service = new CourrielService(expediteur, "pfe@insta.td", utilisateurs);

    @Test
    void unAvisSecondaireSuitLaPreferenceDuDestinataire() {
        Utilisateur ali = new Utilisateur("Haggar", "Ali", "ali@insta.example", "x", Role.ETUDIANT);
        when(utilisateurs.findByEmail("ali@insta.example")).thenReturn(Optional.of(ali));

        service.envoyerSecondaire(" Ali@insta.example ", "Vœux modifiés", "Texte");
        verify(expediteur, times(1)).send(any(SimpleMailMessage.class));

        ali.choisirCourrielsSecondaires(false);
        service.envoyerSecondaire("ali@insta.example", "Vœux modifiés", "Texte");
        verify(expediteur, times(1)).send(any(SimpleMailMessage.class));

        // Un avis important part quelle que soit la préférence.
        service.envoyer("ali@insta.example", "Livrable validé", "Texte");
        verify(expediteur, times(2)).send(any(SimpleMailMessage.class));
    }

    @Test
    void uneAdresseSansCompteRecoitLAvis() {
        when(utilisateurs.findByEmail("externe@entreprise.example")).thenReturn(Optional.empty());
        service.envoyerSecondaire("externe@entreprise.example", "Projet confié", "Texte");
        verify(expediteur).send(any(SimpleMailMessage.class));
    }

    @Test
    void unEchecDEnvoiNeRemontePas() {
        doThrow(new MailSendException("serveur absent")).when(expediteur).send(any(SimpleMailMessage.class));
        service.envoyer("ali@insta.example", "Sujet validé", "Texte");
        verify(utilisateurs, never()).findByEmail(any());
    }

    @Test
    void tenterDitSiLeServeurAAccepteLeMessage() {
        assertThat(service.tenter("ali@insta.example", "Convocation", "Texte")).isTrue();
        doThrow(new MailSendException("serveur absent")).when(expediteur).send(any(SimpleMailMessage.class));
        assertThat(service.tenter("ali@insta.example", "Convocation", "Texte")).isFalse();
    }
}
