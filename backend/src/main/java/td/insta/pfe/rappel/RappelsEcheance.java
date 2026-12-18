package td.insta.pfe.rappel;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.MembreGroupe;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.jalon.Jalon;
import td.insta.pfe.jalon.JalonRepository;
import td.insta.pfe.livrable.LivrableRepository;
import td.insta.pfe.projet.EtatProjet;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Rappels d'échéance (US-33). Chaque matin à 7 h, heure de N'Djamena, chaque étudiant actif dont le
 * projet en cours n'a encore déposé aucune version pour un jalon de l'année active à trois jours
 * au plus de sa date limite reçoit un e-mail et une notification. Le rappel est noté : il n'est jamais
 * renvoyé, même si la date limite change ou si la tâche tourne deux fois. Un jalon ajouté moins de
 * trois jours avant sa date limite a donc lui aussi son rappel, le matin suivant. Au démarrage du
 * serveur, les rappels du jour sont rattrapés s'il était arrêté à 7 h.
 */
@Service
public class RappelsEcheance {

    static final int JOURS_AVANT = 3;

    private static final Logger LOG = LoggerFactory.getLogger(RappelsEcheance.class);

    private final AnneeUniversitaireRepository annees;
    private final JalonRepository jalons;
    private final ProjetRepository projets;
    private final LivrableRepository livrables;
    private final RappelEcheanceRepository rappels;
    private final ApplicationEventPublisher evenements;

    public RappelsEcheance(AnneeUniversitaireRepository annees, JalonRepository jalons, ProjetRepository projets,
            LivrableRepository livrables, RappelEcheanceRepository rappels, ApplicationEventPublisher evenements) {
        this.annees = annees;
        this.jalons = jalons;
        this.projets = projets;
        this.livrables = livrables;
        this.rappels = rappels;
        this.evenements = evenements;
    }

    @Scheduled(cron = "0 0 7 * * *", zone = "Africa/Ndjamena")
    @Transactional
    public int envoyer() {
        return envoyer(Fuseau.aujourdhui());
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void rattraper() {
        envoyer();
    }

    /** Envoie les rappels dus ce jour-là ; renvoie leur nombre. */
    @Transactional
    public int envoyer(LocalDate aujourdhui) {
        AnneeUniversitaire annee = annees.findByActiveTrue().orElse(null);
        if (annee == null) {
            return 0;
        }
        List<Jalon> proches = jalons.findByAnneeIdAndDateLimiteBetweenOrderByDateLimiteAscIdAsc(annee.getId(),
                aujourdhui.plusDays(1), aujourdhui.plusDays(JOURS_AVANT));
        Map<Long, List<Projet>> parFiliere = proches.stream().map(j -> j.getFiliere().getId()).distinct()
                .collect(Collectors.toMap(id -> id, id -> projets.deLaFiliere(id, annee.getId())));
        int envoyes = 0;
        for (Jalon jalon : proches) {
            for (Projet projet : parFiliere.get(jalon.getFiliere().getId())) {
                if (projet.getEtat() == EtatProjet.EN_COURS
                        && !livrables.existsByProjetIdAndJalonId(projet.getId(), jalon.getId())) {
                    envoyes += rappeler(jalon, projet, aujourdhui);
                }
            }
        }
        if (envoyes > 0) {
            LOG.info("{} rappel(s) d'échéance envoyé(s).", envoyes);
        }
        return envoyes;
    }

    private int rappeler(Jalon jalon, Projet projet, LocalDate aujourdhui) {
        int envoyes = 0;
        for (MembreGroupe membre : projet.getGroupe().getMembres()) {
            Utilisateur etudiant = membre.getEtudiant();
            if (etudiant.isActif() && !rappels.existsByJalonIdAndEtudiantId(jalon.getId(), etudiant.getId())) {
                rappels.save(new RappelEcheance(jalon, etudiant));
                evenements.publishEvent(new EcheanceProche(etudiant.getEmail(), etudiant.getPrenom(),
                        projet.getSujet().getTitre(), jalon.getNom(), jalon.getDateLimite(),
                        ChronoUnit.DAYS.between(aujourdhui, jalon.getDateLimite())));
                envoyes++;
            }
        }
        return envoyes;
    }
}
