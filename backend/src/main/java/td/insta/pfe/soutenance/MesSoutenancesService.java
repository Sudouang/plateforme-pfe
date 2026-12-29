package td.insta.pfe.soutenance;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.soutenance.DestinatairesConvocations.Ligne;
import td.insta.pfe.soutenance.DestinatairesConvocations.Place;
import td.insta.pfe.soutenance.MesSoutenancesDtos.AnneePrecedente;
import td.insta.pfe.soutenance.MesSoutenancesDtos.MaSoutenance;
import td.insta.pfe.soutenance.MesSoutenancesDtos.MembreVue;
import td.insta.pfe.structure.Filiere;

/**
 * Les soutenances de la personne connectée (US-48, H-29) : celles des plannings publiés de l'année
 * active, dans toutes les filières, même désactivées depuis la publication. Un brouillon ou une
 * publication retirée ne montre rien. Les lignes viennent de {@link DestinatairesConvocations}, comme
 * la convocation.
 */
@Service
public class MesSoutenancesService {

    private static final Comparator<MaSoutenance> ORDRE = Comparator
            .comparing((MaSoutenance s) -> !s.planifiee())
            .thenComparing(MaSoutenance::date, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(MaSoutenance::heureDebut, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(MaSoutenance::salle, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(MaSoutenance::filiereCode)
            .thenComparing(MaSoutenance::projet);

    private final PlanningRepository plannings;
    private final AnneeUniversitaireRepository annees;
    private final Clock horloge;

    public MesSoutenancesService(PlanningRepository plannings, AnneeUniversitaireRepository annees, Clock horloge) {
        this.plannings = plannings;
        this.annees = annees;
        this.horloge = horloge;
    }

    /** @param utilisateurId l'identité lue dans le jeton, jamais dans un paramètre de la requête */
    @Transactional(readOnly = true)
    public List<MaSoutenance> mes(Long utilisateurId) {
        var annee = annees.findByActiveTrue();
        if (annee.isEmpty()) {
            return List.of();
        }
        return soutenances(plannings.findByAnneeIdAndPublieLeIsNotNull(annee.get().getId()), utilisateurId);
    }

    /**
     * US-54 : les soutenances de l'étudiant pendant les autres années, la plus récente d'abord. Une année où
     * il n'a rien, ou dont le planning n'est pas publié, n'apparaît pas.
     *
     * @param etudiantId l'identité lue dans le jeton, jamais dans un paramètre de la requête
     */
    @Transactional(readOnly = true)
    public List<AnneePrecedente> anneesPrecedentes(Long etudiantId) {
        Map<String, List<Planning>> parAnnee = new LinkedHashMap<>();
        for (Planning p : plannings.publiesAvant(etudiantId)) {
            parAnnee.computeIfAbsent(p.getAnnee().getLibelle(), k -> new ArrayList<>()).add(p);
        }
        return parAnnee.entrySet().stream()
                .map(e -> new AnneePrecedente(e.getKey(), soutenances(e.getValue(), etudiantId)))
                .filter(a -> !a.soutenances().isEmpty()).toList();
    }

    private List<MaSoutenance> soutenances(List<Planning> publies, Long utilisateurId) {
        LocalDateTime maintenant = LocalDateTime.ofInstant(horloge.instant(), Fuseau.TCHAD);
        List<MaSoutenance> resultat = new ArrayList<>();
        for (Planning planning : publies) {
            Filiere filiere = planning.getFiliere();
            for (Ligne l : DestinatairesConvocations.lignesDe(planning, utilisateurId)) {
                resultat.add(vue(filiere, l, maintenant));
            }
        }
        resultat.sort(ORDRE);
        return resultat;
    }

    private static MaSoutenance vue(Filiere filiere, Ligne l, LocalDateTime maintenant) {
        boolean planifiee = l.place() != Place.NON_PLACEE;
        boolean passee = planifiee && !maintenant.isBefore(LocalDateTime.of(l.date(), l.fin()));
        boolean commencee = planifiee && !maintenant.isBefore(LocalDateTime.of(l.date(), l.debut()));
        Long aNoter = l.place().jury() ? l.soutenanceId() : null;
        List<MembreVue> jury = l.jury().stream().map(m -> new MembreVue(m.role(), m.nom())).toList();
        return new MaSoutenance(l.soutenanceId(), filiere.getCode(), filiere.getNom(), planifiee, l.date(), l.debut(),
                l.fin(), l.salle(), l.projet(), l.etudiants(), jury, l.place().libelle, aNoter, commencee,
                passee);
    }
}
