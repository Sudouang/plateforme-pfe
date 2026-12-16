package td.insta.pfe.binome;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.BinomeDtos.RegleFiliere;
import td.insta.pfe.binome.BinomeDtos.Regles;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Binômes permis ou non, par filière et pour l'année active (US-20). Certaines années, un
 * département veut que ses étudiants réalisent leur PFE seuls : le responsable de la filière (ou
 * l'administrateur) interdit alors les binômes. Les invitations en attente sont annulées et leurs
 * auteurs prévenus ; les binômes déjà formés sont conservés.
 */
@Service
@Transactional
public class RegleBinomeService {

    private final BinomeInterditRepository interdits;
    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;
    private final GroupeRepository groupes;
    private final InvitationRepository invitations;
    private final ApplicationEventPublisher evenements;

    public RegleBinomeService(BinomeInterditRepository interdits, PerimetreFilieres perimetre,
            AnneeUniversitaireRepository annees, UtilisateurRepository utilisateurs, GroupeRepository groupes,
            InvitationRepository invitations, ApplicationEventPublisher evenements) {
        this.interdits = interdits;
        this.perimetre = perimetre;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
        this.groupes = groupes;
        this.invitations = invitations;
        this.evenements = evenements;
    }

    /** Invitation annulée parce que la filière interdit les binômes : son auteur est prévenu. */
    public record InvitationAnnulee(String email, String prenomAuteur, String invite, String filiere,
            String annee) {
    }

    @Transactional(readOnly = true)
    public Regles regles(Long utilisateurId) {
        AnneeUniversitaire annee = anneeActive();
        return new Regles(annee.getLibelle(), vues(perimetre.de(utilisateurId), annee));
    }

    public RegleFiliere definir(Long utilisateurId, Long filiereId, boolean autorises) {
        AnneeUniversitaire annee = anneeActive();
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        var existante = interdits.findByFiliereIdAndAnneeId(filiereId, annee.getId());
        if (autorises) {
            existante.ifPresent(interdits::delete);
        } else if (existante.isEmpty()) {
            Utilisateur auteur = utilisateurs.findById(utilisateurId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
            interdits.save(new BinomeInterdit(filiere, annee, auteur));
            annulerInvitations(filiere, annee);
        }
        interdits.flush();
        return vues(List.of(filiere), annee).getFirst();
    }

    private void annulerInvitations(Filiere filiere, AnneeUniversitaire annee) {
        for (Invitation i : invitations.enAttenteDeLaFiliere(filiere.getId(), annee.getId())) {
            i.annuler();
            Utilisateur auteur = i.getGroupe().getMembres().getFirst().getEtudiant();
            evenements.publishEvent(new InvitationAnnulee(auteur.getEmail(), auteur.getPrenom(),
                    i.getInvite().getPrenom() + " " + i.getInvite().getNom(), filiere.getCode(), annee.getLibelle()));
        }
    }

    private List<RegleFiliere> vues(List<Filiere> liste, AnneeUniversitaire annee) {
        Map<Long, BinomeInterdit> parFiliere = new HashMap<>();
        interdits.findByAnneeId(annee.getId()).forEach(b -> parFiliere.put(b.getFiliere().getId(), b));
        Map<Long, Long> binomes = compte(groupes.binomesParFiliere(annee.getId()));
        Map<Long, Long> enAttente = compte(invitations.enAttenteParFiliere(annee.getId()));
        return liste.stream().map(f -> {
            BinomeInterdit b = parFiliere.get(f.getId());
            return new RegleFiliere(f.getId(), f.getCode(), f.getNom(), b == null,
                    b == null ? null : b.getAuteur().getPrenom() + " " + b.getAuteur().getNom(),
                    b == null ? null : b.getDateDecision(),
                    binomes.getOrDefault(f.getId(), 0L), enAttente.getOrDefault(f.getId(), 0L));
        }).toList();
    }

    private static Map<Long, Long> compte(List<Object[]> lignes) {
        Map<Long, Long> m = new HashMap<>();
        lignes.forEach(l -> m.put((Long) l[0], (Long) l[1]));
        return m;
    }

    private AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                "Aucune année universitaire n'est active."));
    }
}
