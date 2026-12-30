package td.insta.pfe.journal;

import java.time.Clock;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Écrit une ligne du journal dans la transaction de l'action (US-55) : les deux sont enregistrées
 * ensemble, ou aucune. Sans transaction en cours, l'appel échoue.
 *
 * <p>Le service appelle le journal en dernier, une fois son action écrite. La ligne ne demande alors aucun
 * verrou exclusif de plus : elle ne fait que partager ceux de l'année et du compte de l'auteur.
 *
 * <p>L'objet et le détail ne contiennent jamais une note, une moyenne, un motif ni une adresse e-mail.
 */
@Component
public class Journal {

    private final JournalRepository lignes;
    private final UtilisateurRepository utilisateurs;
    private final Clock horloge;

    Journal(JournalRepository lignes, UtilisateurRepository utilisateurs, Clock horloge) {
        this.lignes = lignes;
        this.utilisateurs = utilisateurs;
        this.horloge = horloge;
    }

    /**
     * @param filieres le code de la filière, ou de plusieurs
     * @param objet ce qui est concerné : un sujet, un groupe, un étudiant ou une filière
     * @param detail ce qui a changé, ou {@code null}
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void noter(ActionJournal action, Long auteurId, AnneeUniversitaire annee, String filieres, String objet,
            String detail) {
        Utilisateur auteur = utilisateurs.findById(auteurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        lignes.save(new LigneJournal(horloge.instant(), action, auteur, annee, filieres, objet, detail));
    }

    /** « 1 groupe », « 12 groupes ». */
    public static String nombre(long n, String nom) {
        return n + " " + nom + (n > 1 ? "s" : "");
    }

    /** Les étudiants d'un groupe : « Abdel Mahamat et Fatimé Ali ». */
    public static String noms(Groupe groupe) {
        return groupe.getMembres().stream().map(m -> m.getEtudiant().getPrenom() + " " + m.getEtudiant().getNom())
                .collect(Collectors.joining(" et "));
    }
}
