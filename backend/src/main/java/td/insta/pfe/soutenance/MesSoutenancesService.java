package td.insta.pfe.soutenance;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.soutenance.DestinatairesConvocations.Ligne;
import td.insta.pfe.soutenance.DestinatairesConvocations.Place;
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
        LocalDateTime maintenant = LocalDateTime.ofInstant(horloge.instant(), Fuseau.TCHAD);
        List<MaSoutenance> resultat = new ArrayList<>();
        for (Planning planning : plannings.findByAnneeIdAndPublieLeIsNotNull(annee.get().getId())) {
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
