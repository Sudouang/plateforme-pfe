package td.insta.pfe.voeu;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.VerrouFormation;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;
import td.insta.pfe.voeu.VoeuxDtos.CalendrierFiliere;
import td.insta.pfe.voeu.VoeuxDtos.Calendriers;

/**
 * Date limite des vœux par filière pour l'année active (US-22), fixée par le responsable de la
 * filière ou l'administrateur. Les vœux sont ouverts dès qu'elle est fixée et jusqu'à la fin de ce
 * jour, heure de N'Djamena ; ensuite ils sont verrouillés et les binômes ne se forment plus.
 */
@Service
@Transactional
public class CalendrierVoeuxService implements VerrouFormation {

    private final CalendrierVoeuxRepository calendriers;
    private final ListeVoeuxRepository listes;
    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;
    private final ApplicationEventPublisher evenements;

    public CalendrierVoeuxService(CalendrierVoeuxRepository calendriers, ListeVoeuxRepository listes,
            PerimetreFilieres perimetre, AnneeUniversitaireRepository annees, UtilisateurRepository utilisateurs,
            ApplicationEventPublisher evenements) {
        this.calendriers = calendriers;
        this.listes = listes;
        this.perimetre = perimetre;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
        this.evenements = evenements;
    }

    /** Vrai si la date limite est fixée et pas encore passée. */
    public static boolean ouverts(CalendrierVoeux c) {
        return c != null && !Fuseau.aujourdhui().isAfter(c.getDateLimite());
    }

    /** Vrai si la date limite est passée : vœux et binômes sont figés pour l'affectation. */
    public static boolean clos(CalendrierVoeux c) {
        return c != null && Fuseau.aujourdhui().isAfter(c.getDateLimite());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> raison(Long filiereId, Long anneeId) {
        return calendriers.findByFiliereIdAndAnneeId(filiereId, anneeId).filter(CalendrierVoeuxService::clos)
                .map(c -> "La date limite des vœux (" + Formats.date(c.getDateLimite())
                        + ") est passée : les binômes ne peuvent plus être formés.");
    }

    @Transactional(readOnly = true)
    public Calendriers calendriers(Long utilisateurId) {
        AnneeUniversitaire annee = anneeActive();
        return new Calendriers(annee.getLibelle(), annee.getDateFin(), vues(perimetre.de(utilisateurId), annee));
    }

    public CalendrierFiliere fixer(Long utilisateurId, Long filiereId, LocalDate dateLimite) {
        AnneeUniversitaire annee = anneeActive();
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        if (dateLimite.isBefore(Fuseau.aujourdhui())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La date limite ne peut pas être déjà passée.");
        }
        if (dateLimite.isAfter(annee.getDateFin())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La date limite doit tomber avant la fin de "
                    + "l'année " + annee.getLibelle() + " (" + Formats.date(annee.getDateFin()) + ").");
        }
        Utilisateur auteur = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        calendriers.findByFiliereIdAndAnneeId(filiereId, annee.getId()).ifPresentOrElse(c -> {
            if (clos(c)) {
                evenements.publishEvent(new VoeuxRouverts(filiereId, annee.getId(), utilisateurId));
            }
            c.fixer(dateLimite, auteur);
        }, () -> calendriers.save(new CalendrierVoeux(filiere, annee, dateLimite, auteur)));
        calendriers.flush();
        return vues(List.of(filiere), annee).getFirst();
    }

    private List<CalendrierFiliere> vues(List<Filiere> liste, AnneeUniversitaire annee) {
        Map<Long, CalendrierVoeux> parFiliere = new HashMap<>();
        calendriers.findByAnneeId(annee.getId()).forEach(c -> parFiliere.put(c.getFiliere().getId(), c));
        Map<Long, Long> avecVoeux = new HashMap<>();
        listes.groupesAvecVoeuxParFiliere(annee.getId()).forEach(l -> avecVoeux.put((Long) l[0], (Long) l[1]));
        return liste.stream().map(f -> {
            CalendrierVoeux c = parFiliere.get(f.getId());
            return new CalendrierFiliere(f.getId(), f.getCode(), f.getNom(), c == null ? null : c.getDateLimite(),
                    c == null ? null : c.getAuteur().getPrenom() + " " + c.getAuteur().getNom(),
                    c == null ? null : c.getDateDecision(), ouverts(c), avecVoeux.getOrDefault(f.getId(), 0L));
        }).toList();
    }

    private AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                "Aucune année universitaire n'est active."));
    }
}
