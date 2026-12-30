package td.insta.pfe.tableau;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.jalon.JalonDtos.JalonVue;
import td.insta.pfe.jalon.JalonDtos.MesJalons;
import td.insta.pfe.jalon.JalonDtos.ProjetSuivi;
import td.insta.pfe.jalon.JalonDtos.SuiviFiliere;
import td.insta.pfe.jalon.JalonService;
import td.insta.pfe.livrable.LivrableDtos.LivrableVue;
import td.insta.pfe.livrable.StatutRelecture;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.reunion.ReunionDtos.ProjetReunions;
import td.insta.pfe.reunion.ReunionDtos.TacheVue;
import td.insta.pfe.reunion.ReunionService;
import td.insta.pfe.tableau.TableauDtos.ARelire;
import td.insta.pfe.tableau.TableauDtos.ProjetEncadre;
import td.insta.pfe.tableau.TableauDtos.TableauEncadrant;

/**
 * Tableau de bord de l'encadrant (US-35), assemblé à partir des pages Jalons et Réunions : pour
 * chaque projet suivi, les jalons validés et en retard (même règle que l'avancement, US-31), la
 * dernière réunion et les tâches en retard ; puis les dernières versions qui attendent sa relecture.
 */
@Service
@Transactional(readOnly = true)
public class TableauEncadrantService {

    private final JalonService jalons;
    private final ReunionService reunions;

    public TableauEncadrantService(JalonService jalons, ReunionService reunions) {
        this.jalons = jalons;
        this.reunions = reunions;
    }

    public TableauEncadrant tableau(Long encadrantId) {
        MesJalons mesJalons = jalons.mesJalons(encadrantId);
        Map<Long, ProjetReunions> parProjet = new HashMap<>();
        reunions.mesReunions(encadrantId).projets().forEach(p -> parProjet.put(p.id(), p));
        LocalDate aujourdhui = Fuseau.aujourdhui();
        List<ProjetEncadre> projets = new ArrayList<>();
        List<ARelire> aRelire = new ArrayList<>();
        for (SuiviFiliere filiere : mesJalons.filieres()) {
            Map<Long, String> noms = new HashMap<>();
            filiere.jalons().forEach(j -> noms.put(j.id(), j.nom()));
            for (ProjetSuivi suivi : filiere.projets()) {
                // Versions les plus récentes d'abord pour chaque jalon : la première vue est la dernière.
                Map<Long, LivrableVue> dernieres = new HashMap<>();
                suivi.livrables().forEach(l -> dernieres.putIfAbsent(l.jalonId(), l));
                List<ARelire> siens = dernieres.values().stream()
                        .filter(l -> l.statut() == StatutRelecture.EN_ATTENTE)
                        .map(l -> new ARelire(l.id(), suivi.id(), suivi.titre(), suivi.etudiants(),
                                noms.get(l.jalonId()), l.version(), l.deposeLe(),
                                attente(l, aujourdhui), l.enRetard()))
                        .toList();
                aRelire.addAll(siens);
                projets.add(projet(filiere, suivi, dernieres, parProjet.get(suivi.id()), siens.size()));
            }
        }
        projets.sort(Comparator.comparing((ProjetEncadre p) -> p.retards().isEmpty()));
        aRelire.sort(Comparator.comparing(ARelire::deposeLe));
        return new TableauEncadrant(mesJalons.annee(), projets, aRelire);
    }

    private static long attente(LivrableVue l, LocalDate aujourdhui) {
        return ChronoUnit.DAYS.between(LocalDate.ofInstant(l.deposeLe(), Fuseau.TCHAD), aujourdhui);
    }

    private static ProjetEncadre projet(SuiviFiliere filiere, ProjetSuivi suivi, Map<Long, LivrableVue> dernieres,
            ProjetReunions reunionsDuProjet, int aRelire) {
        int valides = 0;
        List<String> retards = new ArrayList<>();
        for (JalonVue j : filiere.jalons()) {
            LivrableVue derniere = dernieres.get(j.id());
            boolean valide = derniere != null && derniere.statut() == StatutRelecture.VALIDE;
            if (valide) {
                valides++;
            } else if (j.passe() && Projet.attendu(j.dateLimite(), suivi.reprisLe())) {
                retards.add(j.nom());
            }
        }
        LocalDate derniereReunion = null;
        int tachesEnRetard = 0;
        if (reunionsDuProjet != null && !reunionsDuProjet.reunions().isEmpty()) {
            derniereReunion = reunionsDuProjet.reunions().getFirst().date();
            tachesEnRetard = (int) reunionsDuProjet.reunions().stream().flatMap(r -> r.taches().stream())
                    .filter(TacheVue::enRetard).count();
        }
        return new ProjetEncadre(suivi.id(), suivi.titre(), filiere.code(), suivi.etudiants(), valides,
                filiere.jalons().size(), retards, derniereReunion, tachesEnRetard, aRelire);
    }
}
