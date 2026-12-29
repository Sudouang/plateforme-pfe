package td.insta.pfe.soutenance;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.ConstatAnnee;
import td.insta.pfe.annee.ConstatAnnee.Element;
import td.insta.pfe.annee.ControleAnnee;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.projet.EtatProjet;
import td.insta.pfe.projet.ProjetRepository;

/**
 * Avant d'archiver une année (US-54) : les soutenances à venir et les envois en cours bloquent ; un
 * planning non publié ou une soutenance non placée se signalent seulement.
 */
@Component
class ControleSoutenances implements ControleAnnee {

    private final PlanningRepository plannings;
    private final ProjetRepository projets;
    private final EnvoiConvocationsRepository envois;
    private final EnvoisEnCours enCours;
    private final Clock horloge;

    ControleSoutenances(PlanningRepository plannings, ProjetRepository projets, EnvoiConvocationsRepository envois,
            EnvoisEnCours enCours, Clock horloge) {
        this.plannings = plannings;
        this.projets = projets;
        this.envois = envois;
        this.enCours = enCours;
        this.horloge = horloge;
    }

    @Override
    public List<ConstatAnnee> constats(AnneeUniversitaire annee, Long administrateurId) {
        Instant maintenant = horloge.instant();
        List<Planning> tous = plannings.findByAnneeId(annee.getId());
        List<Planning> publies = tous.stream().filter(Planning::estPublie).toList();
        Set<Long> filieresPubliees = publies.stream().map(p -> p.getFiliere().getId()).collect(Collectors.toSet());

        List<Element> aVenir = publies.stream().flatMap(p -> p.getSoutenances().stream())
                .filter(s -> !s.estCommencee(maintenant))
                .map(s -> new Element("a" + s.getId(), "« " + s.getProjet().getSujet().getTitre() + " », le "
                        + Formats.date(s.getCreneau().getDate()))).toList();
        List<Element> envoisEnCours = envois.findByAnneeId(annee.getId()).stream()
                .filter(e -> enCours.contient(e.getId()))
                .map(e -> new Element("e" + e.getId(), e.getNature() == NatureEnvoi.RETRAIT
                        ? "Avis de retrait" : "Convocations")).toList();
        // Une filière qui a des projets en cours, avec ou sans planning brouillon.
        List<Element> nonPublies = projets.filieres(annee.getId(), EtatProjet.EN_COURS).stream()
                .filter(f -> !filieresPubliees.contains(f.getId()))
                .map(f -> new Element("f" + f.getId(), f.getCode() + " – " + f.getNom())).toList();
        List<Element> nonPlacees = publies.stream().flatMap(p -> p.getNonPlacees().stream()
                .map(n -> new Element("p" + n.getProjet().getId(), "« " + n.getProjet().getSujet().getTitre() + " », "
                        + p.getFiliere().getCode()))).toList();

        return Stream.of(
                ConstatAnnee.siPresent(true, "soutenance publiée est à venir", "soutenances publiées sont à venir",
                        "L'archivage attend la dernière soutenance publiée.", aVenir),
                ConstatAnnee.siPresent(true, "envoi d'e-mails est en cours", "envois d'e-mails sont en cours",
                        "Attendez la fin, puis recommencez.", envoisEnCours),
                ConstatAnnee.siPresent(false, "planning de soutenances n'est pas publié",
                        "plannings de soutenances ne sont pas publiés",
                        "Les projets concernés n'auront ni date de soutenance ni note.", nonPublies),
                ConstatAnnee.siPresent(false, "soutenance n'est pas placée", "soutenances ne sont pas placées",
                        "Les projets concernés n'auront ni date de soutenance ni note.", nonPlacees))
                .flatMap(Function.identity()).toList();
    }
}
