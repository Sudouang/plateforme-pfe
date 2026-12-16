package td.insta.pfe.structure;

import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Filières sur lesquelles un utilisateur décide pour l'année (binômes permis, date limite des
 * vœux) : toutes les filières actives pour l'administrateur, celles dont il a la charge pour un
 * responsable.
 */
@Component
@Transactional(readOnly = true)
public class PerimetreFilieres {

    private final FiliereRepository filieres;
    private final UtilisateurRepository utilisateurs;

    public PerimetreFilieres(FiliereRepository filieres, UtilisateurRepository utilisateurs) {
        this.filieres = filieres;
        this.utilisateurs = utilisateurs;
    }

    public List<Filiere> de(Long utilisateurId) {
        Utilisateur u = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (u.getRole() == Role.ADMINISTRATEUR) {
            return filieres.findByActifTrueOrderByDepartementNomAscNomAsc();
        }
        List<Filiere> siennes = filieres.findByResponsableIdAndActifTrue(utilisateurId).stream()
                .sorted(Comparator.comparing(Filiere::getCode)).toList();
        if (u.getRole() != Role.RESPONSABLE || siennes.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Vous n'êtes responsable d'aucune filière active : l'administrateur doit vous en confier une.");
        }
        return siennes;
    }

    /** Une filière du périmètre ; introuvable sinon, pour ne rien révéler des autres. */
    public Filiere filiere(Long utilisateurId, Long filiereId) {
        return de(utilisateurId).stream().filter(f -> f.getId().equals(filiereId)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Filière introuvable."));
    }
}
