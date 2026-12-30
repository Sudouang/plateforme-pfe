package td.insta.pfe.tableau;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import td.insta.pfe.binome.BinomeDtos.Etudiant;
import td.insta.pfe.binome.BinomeDtos.MonBinome;
import td.insta.pfe.binome.BinomeService;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.evaluation.MesResultatsService;
import td.insta.pfe.jalon.JalonDtos.JalonVue;
import td.insta.pfe.jalon.JalonDtos.MesJalons;
import td.insta.pfe.jalon.JalonDtos.ProjetSuivi;
import td.insta.pfe.jalon.JalonDtos.SuiviFiliere;
import td.insta.pfe.jalon.JalonService;
import td.insta.pfe.livrable.LivrableDtos.LivrableVue;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.reunion.ReunionDtos.ProjetReunions;
import td.insta.pfe.reunion.ReunionDtos.ReunionVue;
import td.insta.pfe.reunion.ReunionService;
import td.insta.pfe.tableau.TableauDtos.DerniereReunion;
import td.insta.pfe.tableau.TableauDtos.Echeance;
import td.insta.pfe.tableau.TableauDtos.Etapes;
import td.insta.pfe.tableau.TableauDtos.Etat;
import td.insta.pfe.tableau.TableauDtos.ProjetResume;
import td.insta.pfe.tableau.TableauDtos.Relecture;
import td.insta.pfe.tableau.TableauDtos.TableauEtudiant;
import td.insta.pfe.voeu.VoeuxDtos.MesVoeux;
import td.insta.pfe.voeu.VoeuxService;

/**
 * Tableau de bord de l'étudiant (US-34), assemblé à partir de ses pages : avant l'affectation, où
 * il en est de son binôme et de ses vœux ; ensuite, son sujet, le prochain jalon et l'état de son
 * livrable, les jalons en retard, les trois dernières relectures de l'encadrant et la dernière
 * réunion avec ses tâches à faire. Il signale aussi un résultat publié, sans la note (US-53).
 */
@Service
@Transactional(readOnly = true)
public class TableauEtudiantService {

    static final int RELECTURES = 3;

    private final BinomeService binomes;
    private final VoeuxService voeux;
    private final JalonService jalons;
    private final ReunionService reunions;
    private final MesResultatsService resultats;

    public TableauEtudiantService(BinomeService binomes, VoeuxService voeux, JalonService jalons,
            ReunionService reunions, MesResultatsService resultats) {
        this.binomes = binomes;
        this.voeux = voeux;
        this.jalons = jalons;
        this.reunions = reunions;
        this.resultats = resultats;
    }

    public TableauEtudiant tableau(Long etudiantId) {
        MonBinome binome = binomes.etat(etudiantId);
        MesVoeux mesVoeux = voeux.etat(etudiantId);
        ProjetReunions suivi = reunions.mesReunions(etudiantId).projets().stream().findFirst().orElse(null);
        if (binome.dejaSoutenu() != null) {
            return new TableauEtudiant(binome.annee(), binome.filiere(), null, null, null, List.of(), List.of(), null,
                    false, binome.dejaSoutenu());
        }
        if (suivi == null) {
            return new TableauEtudiant(binome.annee(), binome.filiere(), null, etapes(binome, mesVoeux, etudiantId),
                    null, List.of(), List.of(), null, false, null);
        }
        ProjetResume projet = new ProjetResume(suivi.id(), suivi.titre(), suivi.encadrant(),
                mesVoeux.sujetAffecte() == null ? null : mesVoeux.sujetAffecte().entreprise(), suivi.etudiants());
        MesJalons mesJalons = jalons.mesJalons(etudiantId);
        SuiviFiliere filiere = mesJalons.filieres().stream().findFirst().orElse(null);
        List<JalonVue> calendrier = filiere == null ? List.of() : filiere.jalons();
        ProjetSuivi sien = filiere == null ? null : filiere.projets().stream().findFirst().orElse(null);
        List<LivrableVue> deposes = sien == null ? List.of() : sien.livrables();
        LocalDate reprisLe = sien == null ? null : sien.reprisLe();
        // Les versions arrivent les plus récentes d'abord pour chaque jalon : la première vue est la dernière.
        Map<Long, LivrableVue> dernieres = new HashMap<>();
        deposes.forEach(l -> dernieres.putIfAbsent(l.jalonId(), l));
        LocalDate aujourdhui = Fuseau.aujourdhui();
        List<Echeance> echeances = calendrier.stream()
                .map(j -> echeance(j, dernieres.get(j.id()), aujourdhui)).toList();
        Echeance prochaine = echeances.stream().filter(e -> e.jours() >= 0).findFirst().orElse(null);
        List<Echeance> retards = echeances.stream().filter(e -> e.jours() < 0 && e.etat() != Etat.VALIDE
                && Projet.attendu(e.dateLimite(), reprisLe)).toList();
        Map<Long, String> noms = new HashMap<>();
        calendrier.forEach(j -> noms.put(j.id(), j.nom()));
        List<Relecture> relectures = deposes.stream().filter(l -> l.reluLe() != null)
                .sorted(Comparator.comparing(LivrableVue::reluLe).reversed())
                .limit(RELECTURES)
                .map(l -> new Relecture(noms.get(l.jalonId()), l.version(), l.statut(), l.commentaire(), l.reluPar(),
                        l.reluLe()))
                .toList();
        return new TableauEtudiant(binome.annee(), binome.filiere(), projet, null, prochaine, retards, relectures,
                reunion(suivi), resultats.publie(etudiantId), null);
    }

    static Echeance echeance(JalonVue j, LivrableVue derniere, LocalDate aujourdhui) {
        long jours = ChronoUnit.DAYS.between(aujourdhui, j.dateLimite());
        Etat etat = derniere == null ? Etat.AUCUN : Etat.valueOf(derniere.statut().name());
        return new Echeance(j.id(), j.nom(), j.dateLimite(), jours, etat,
                derniere == null ? null : derniere.version());
    }

    private static DerniereReunion reunion(ProjetReunions suivi) {
        if (suivi.reunions().isEmpty()) {
            return null;
        }
        ReunionVue r = suivi.reunions().getFirst();
        return new DerniereReunion(r.id(), r.date(), r.resume(), suivi.encadrant(), r.taches().size(),
                r.taches().stream().filter(t -> !t.faite()).toList());
    }

    private static Etapes etapes(MonBinome binome, MesVoeux mesVoeux, Long etudiantId) {
        String camarade = binome.membres().stream().filter(m -> !Objects.equals(m.id(), etudiantId))
                .map(TableauEtudiantService::nom).findFirst().orElse(null);
        String invitation = binome.invitationEnvoyee() == null ? null : nom(binome.invitationEnvoyee().etudiant());
        return new Etapes(binome.binomesAutorises(), binome.complet(), camarade, invitation,
                binome.invitationsRecues().size(), mesVoeux.voeux().size(), mesVoeux.dateLimite(),
                mesVoeux.ouverts());
    }

    private static String nom(Etudiant e) {
        return e.prenom() + " " + e.nom();
    }
}
