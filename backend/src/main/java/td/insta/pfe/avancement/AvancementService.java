package td.insta.pfe.avancement;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.avancement.AvancementDtos.Avancement;
import td.insta.pfe.avancement.AvancementDtos.AvancementFiliere;
import td.insta.pfe.avancement.AvancementDtos.Etat;
import td.insta.pfe.avancement.AvancementDtos.EtatJalon;
import td.insta.pfe.avancement.AvancementDtos.JalonAvancement;
import td.insta.pfe.avancement.AvancementDtos.ProjetAvancement;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.jalon.Jalon;
import td.insta.pfe.jalon.JalonRepository;
import td.insta.pfe.livrable.Livrable;
import td.insta.pfe.livrable.LivrableRepository;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Utilisateur;

/**
 * Avancement des projets de l'année active (US-31), pour le responsable de chaque filière et
 * l'administrateur. Un jalon avance avec les livrables que l'encadrant a validés : seule compte la
 * dernière version déposée. Un projet est en retard sur un jalon dont la date limite est passée
 * sans version validée ; le jour limite lui-même reste dans les temps.
 */
@Service
@Transactional(readOnly = true)
public class AvancementService {

    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final JalonRepository jalons;
    private final ProjetRepository projets;
    private final LivrableRepository livrables;

    public AvancementService(PerimetreFilieres perimetre, AnneeUniversitaireRepository annees, JalonRepository jalons,
            ProjetRepository projets, LivrableRepository livrables) {
        this.perimetre = perimetre;
        this.annees = annees;
        this.jalons = jalons;
        this.projets = projets;
        this.livrables = livrables;
    }

    public Avancement avancement(Long utilisateurId) {
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(
                HttpStatus.CONFLICT, "Aucune année universitaire n'est active."));
        List<Filiere> filieres = perimetre.de(utilisateurId);
        if (filieres.isEmpty()) {
            return new Avancement(annee.getLibelle(), List.of());
        }
        List<Long> ids = filieres.stream().map(Filiere::getId).toList();
        Map<Long, List<Jalon>> calendriers = jalons
                .findByAnneeIdAndFiliereIdInOrderByDateLimiteAscIdAsc(annee.getId(), ids).stream()
                .collect(Collectors.groupingBy(j -> j.getFiliere().getId()));
        Map<Long, List<Projet>> parFiliere = projets.desFilieres(ids, annee.getId()).stream()
                .collect(Collectors.groupingBy(p -> p.getGroupe().getFiliere().getId()));
        List<Long> projetIds = parFiliere.values().stream().flatMap(List::stream).map(Projet::getId).toList();
        // Versions les plus récentes d'abord : la première vue pour un couple (projet, jalon) est la dernière.
        Map<String, Livrable> dernieres = new HashMap<>();
        if (!projetIds.isEmpty()) {
            livrables.findByProjetIdInOrderByJalonDateLimiteAscVersionDesc(projetIds)
                    .forEach(l -> dernieres.putIfAbsent(cle(l.getProjet().getId(), l.getJalon().getId()), l));
        }
        LocalDate aujourdhui = Fuseau.aujourdhui();
        return new Avancement(annee.getLibelle(), filieres.stream()
                .map(f -> filiere(f, calendriers.getOrDefault(f.getId(), List.of()),
                        parFiliere.getOrDefault(f.getId(), List.of()), dernieres, aujourdhui))
                .toList());
    }

    private static AvancementFiliere filiere(Filiere f, List<Jalon> calendrier, List<Projet> siens,
            Map<String, Livrable> dernieres, LocalDate aujourdhui) {
        List<ProjetAvancement> lignes = new ArrayList<>();
        for (Projet p : siens) {
            List<EtatJalon> etats = calendrier.stream()
                    .map(j -> etat(j, dernieres.get(cle(p.getId(), j.getId())), aujourdhui, p.jourDeReprise()))
                    .toList();
            int retards = (int) etats.stream().filter(EtatJalon::enRetard).count();
            lignes.add(new ProjetAvancement(p.getId(), p.getSujet().getTitre(), etudiants(p), nom(p.getEncadrant()),
                    etats, retards));
        }
        lignes.sort(Comparator.comparing((ProjetAvancement l) -> l.retards() == 0)
                .thenComparing(ProjetAvancement::titre, String.CASE_INSENSITIVE_ORDER));

        List<JalonAvancement> jalonsVus = new ArrayList<>();
        for (int i = 0; i < calendrier.size(); i++) {
            Jalon j = calendrier.get(i);
            int rang = i;
            List<EtatJalon> colonne = lignes.stream().map(l -> l.jalons().get(rang)).toList();
            int valides = (int) colonne.stream().filter(e -> e.etat() == Etat.VALIDE).count();
            int deposes = (int) colonne.stream().filter(e -> e.etat() != Etat.AUCUN).count();
            int enRetard = (int) colonne.stream().filter(EtatJalon::enRetard).count();
            Integer pourcentage = lignes.isEmpty() ? null : Math.round(valides * 100f / lignes.size());
            jalonsVus.add(new JalonAvancement(j.getId(), j.getNom(), j.getDateLimite(),
                    j.getDateLimite().isBefore(aujourdhui), lignes.size(), valides, deposes, pourcentage, enRetard));
        }
        int projetsEnRetard = (int) lignes.stream().filter(l -> l.retards() > 0).count();
        return new AvancementFiliere(f.getId(), f.getCode(), f.getNom(), jalonsVus, lignes, projetsEnRetard);
    }

    /** {@code reprisLe} : jour de la reprise (US-80) ; un jalon passé avant n'est pas en retard. */
    static EtatJalon etat(Jalon j, Livrable derniere, LocalDate aujourdhui, LocalDate reprisLe) {
        boolean passe = j.getDateLimite().isBefore(aujourdhui) && Projet.attendu(j.getDateLimite(), reprisLe);
        if (derniere == null) {
            return new EtatJalon(j.getId(), Etat.AUCUN, null, null, false, passe);
        }
        Etat etat = Etat.valueOf(derniere.getStatut().name());
        return new EtatJalon(j.getId(), etat, derniere.getVersion(), derniere.getDeposeLe(), derniere.isEnRetard(),
                passe && etat != Etat.VALIDE);
    }

    private static String cle(Long projetId, Long jalonId) {
        return projetId + ":" + jalonId;
    }

    private static String etudiants(Projet p) {
        return p.getGroupe().getMembres().stream().map(m -> nom(m.getEtudiant())).collect(Collectors.joining(" et "));
    }

    private static String nom(Utilisateur u) {
        return u.getPrenom() + " " + u.getNom();
    }
}
