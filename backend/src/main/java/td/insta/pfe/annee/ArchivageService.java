package td.insta.pfe.annee;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import td.insta.pfe.annee.AnneeDtos.AnneeVue;
import td.insta.pfe.annee.AnneeDtos.ConstatVue;
import td.insta.pfe.annee.AnneeDtos.ControleVue;
import td.insta.pfe.annee.AnneeDtos.DemandeArchivage;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Archivage d'une année (US-54, BF-29) : définitif, pour une année terminée et non active. Ensuite,
 * {@link GardeAnnee} refuse toute écriture sur ses données.
 */
@Service
@Transactional
public class ArchivageService {

    private static final Logger LOG = LoggerFactory.getLogger(ArchivageService.class);

    private final AnneeUniversitaireRepository annees;
    private final List<ControleAnnee> controles;
    private final EntityManager entityManager;
    private final Clock horloge;

    ArchivageService(AnneeUniversitaireRepository annees, List<ControleAnnee> controles, EntityManager entityManager,
            Clock horloge) {
        this.annees = annees;
        this.controles = controles;
        this.entityManager = entityManager;
        this.horloge = horloge;
    }

    @Transactional(readOnly = true)
    public ControleVue controle(Long administrateurId, Long anneeId) {
        return controle(annees.findById(anneeId).orElseThrow(ArchivageService::introuvable), administrateurId);
    }

    public AnneeVue archiver(Long administrateurId, Long anneeId, DemandeArchivage demande) {
        // Verrou d'abord : les écritures déjà commencées se terminent, et le contrôle les voit.
        AnneeUniversitaire annee = annees.verrouiller(anneeId).orElseThrow(ArchivageService::introuvable);
        if (!annee.getLibelle().equals(demande.libelle().trim())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Recopiez exactement le libellé de l'année à archiver : " + annee.getLibelle() + ".");
        }
        ControleVue controle = controle(annee, administrateurId);
        if (!controle.conditions().isEmpty()) {
            throw conflit(String.join(" ", controle.conditions()));
        }
        if (!controle.blocages().isEmpty()) {
            throw conflit(annee.getLibelle() + " ne peut pas être archivée. " + controle.blocages().stream()
                    .map(c -> c.titre() + ". " + c.conseil()).collect(Collectors.joining(" ")));
        }
        if (!controle.liste().equals(demande.liste())) {
            throw conflit("La situation de l'année a changé depuis votre affichage : rien n'a été archivé. "
                    + "Vérifiez la nouvelle liste avant d'archiver.");
        }
        annee.archiver(entityManager.getReference(Utilisateur.class, administrateurId), horloge.instant());
        annees.flush();
        LOG.info("Année {} archivée.", annee.getLibelle());
        return AnneeVue.de(annee);
    }

    private ControleVue controle(AnneeUniversitaire annee, Long administrateurId) {
        if (annee.isArchivee()) {
            throw conflit("L'année " + annee.getLibelle() + " est déjà archivée.");
        }
        List<String> conditions = new ArrayList<>();
        if (annee.isActive()) {
            conditions.add("L'année " + annee.getLibelle() + " est active : rendez d'abord une autre année active.");
        }
        LocalDate aujourdhui = Fuseau.aujourdhui(horloge);
        if (!aujourdhui.isAfter(annee.getDateFin())) {
            conditions.add("L'année " + annee.getLibelle() + " se termine le " + Formats.date(annee.getDateFin())
                    + " : elle ne s'archive qu'après cette date.");
        }
        List<ConstatAnnee> constats = controles.stream()
                .flatMap(c -> c.constats(annee, administrateurId).stream()).toList();
        // Des identifiants et des états seulement, triés : la même situation donne toujours la même liste.
        String liste = constats.stream().filter(c -> !c.bloquant()).flatMap(c -> c.elements().stream())
                .map(ConstatAnnee.Element::cle).sorted().collect(Collectors.joining(","));
        return new ControleVue(annee.getLibelle(), conditions, vues(constats, true), vues(constats, false), liste);
    }

    private static List<ConstatVue> vues(List<ConstatAnnee> constats, boolean bloquants) {
        return constats.stream().filter(c -> c.bloquant() == bloquants).map(ConstatVue::de).toList();
    }

    private static ResponseStatusException introuvable() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Année universitaire introuvable.");
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
