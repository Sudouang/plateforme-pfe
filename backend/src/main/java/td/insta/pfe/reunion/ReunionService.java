package td.insta.pfe.reunion;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.binome.MembreGroupe;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.reunion.ReunionDtos.DemandeEtat;
import td.insta.pfe.reunion.ReunionDtos.DemandeReunion;
import td.insta.pfe.reunion.ReunionDtos.LigneTache;
import td.insta.pfe.reunion.ReunionDtos.MesReunions;
import td.insta.pfe.reunion.ReunionDtos.ProjetReunions;
import td.insta.pfe.reunion.ReunionDtos.ReunionConsignee;
import td.insta.pfe.reunion.ReunionDtos.ReunionVue;
import td.insta.pfe.reunion.ReunionDtos.TacheAnnoncee;
import td.insta.pfe.reunion.ReunionDtos.TacheVue;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Réunions d'encadrement (US-30). L'encadrant du projet consigne chaque réunion tenue avec le
 * groupe : date, résumé et tâches à échéance facultative ; il la corrige ou la supprime tant que
 * l'année est active. Les membres du groupe sont prévenus à l'enregistrement. Le groupe et
 * l'encadrant voient les réunions et marquent les tâches faites.
 */
@Service
@Transactional
public class ReunionService {

    public static final int RESUME_MAX = 4000;
    public static final int LIBELLE_MAX = 300;
    public static final int TACHES_MAX = 20;

    private final ReunionRepository reunions;
    private final TacheReunionRepository taches;
    private final ProjetRepository projets;
    private final GroupeRepository groupes;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;
    private final ApplicationEventPublisher evenements;

    public ReunionService(ReunionRepository reunions, TacheReunionRepository taches, ProjetRepository projets,
            GroupeRepository groupes, AnneeUniversitaireRepository annees, UtilisateurRepository utilisateurs,
            ApplicationEventPublisher evenements) {
        this.reunions = reunions;
        this.taches = taches;
        this.projets = projets;
        this.groupes = groupes;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
        this.evenements = evenements;
    }

    /** Ce qui reste d'une demande une fois contrôlée et nettoyée. */
    private record Saisie(LocalDate date, String resume, List<LigneTache> taches) {
    }

    /** Le projet de l'étudiant, ou les projets que l'encadrant suit, et leurs réunions. */
    @Transactional(readOnly = true)
    public MesReunions mesReunions(Long utilisateurId) {
        AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(
                HttpStatus.CONFLICT, "Aucune année universitaire n'est active."));
        Utilisateur u = utilisateur(utilisateurId);
        List<Projet> suivis = u.getRole() == Role.ETUDIANT
                ? groupes.deLEtudiant(utilisateurId, annee.getId())
                        .flatMap(g -> projets.findByGroupeId(g.getId())).stream().toList()
                : projets.encadresPar(utilisateurId, annee.getId()).stream()
                        .sorted(Comparator.comparing((Projet p) -> p.getGroupe().getFiliere().getCode())
                                .thenComparing(p -> p.getSujet().getTitre()))
                        .toList();
        LocalDate aujourdhui = Fuseau.aujourdhui();
        Map<Long, List<ReunionVue>> parProjet = suivis.isEmpty() ? Map.of()
                : reunions.findByProjetIdInOrderByDateReunionDescIdDesc(suivis.stream().map(Projet::getId).toList())
                        .stream().collect(Collectors.groupingBy(r -> r.getProjet().getId(),
                                Collectors.mapping(r -> ReunionVue.de(r, aujourdhui), Collectors.toList())));
        return new MesReunions(annee.getLibelle(), annee.getDateDebut(), annee.getDateFin(), suivis.stream()
                .map(p -> new ProjetReunions(p.getId(), p.getSujet().getTitre(), p.getGroupe().getFiliere().getCode(),
                        p.getGroupe().getMembres().stream().map(m -> ReunionDtos.nom(m.getEtudiant()))
                                .collect(Collectors.joining(" et ")),
                        ReunionDtos.nom(p.getEncadrant()), parProjet.getOrDefault(p.getId(), List.of())))
                .toList());
    }

    /** L'encadrant consigne une réunion ; chaque membre actif du groupe reçoit le compte rendu. */
    public ReunionVue consigner(Long encadrantId, Long projetId, DemandeReunion demande) {
        Utilisateur encadrant = utilisateur(encadrantId);
        Projet projet = projets.findById(projetId).filter(p -> suit(encadrant, p))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Projet introuvable."));
        exigerEncadrant(projet, encadrantId);
        Saisie s = valider(demande, projet);
        Reunion r = new Reunion(projet, s.date(), s.resume(), encadrant);
        s.taches().forEach(t -> r.ajouter(t.libelle(), t.echeance()));
        reunions.saveAndFlush(r);
        List<TacheAnnoncee> annoncees = s.taches().stream().map(t -> new TacheAnnoncee(t.libelle(), t.echeance()))
                .toList();
        projet.getGroupe().getMembres().stream().map(MembreGroupe::getEtudiant).filter(Utilisateur::isActif)
                .forEach(e -> evenements.publishEvent(new ReunionConsignee(e.getEmail(), e.getPrenom(),
                        ReunionDtos.nom(encadrant), projet.getSujet().getTitre(), s.date(), s.resume(), annoncees)));
        return ReunionVue.de(r, Fuseau.aujourdhui());
    }

    /**
     * L'encadrant corrige un compte rendu, sans nouveau courriel. Les tâches gardées (avec leur id)
     * conservent leur état ; celles qui manquent sont supprimées ; celles sans id sont ajoutées.
     */
    public ReunionVue corriger(Long encadrantId, Long reunionId, DemandeReunion demande) {
        Reunion r = reunionDeLEncadrant(encadrantId, reunionId);
        Saisie s = valider(demande, r.getProjet());
        Map<Long, TacheReunion> existantes = r.getTaches().stream()
                .collect(Collectors.toMap(TacheReunion::getId, Function.identity()));
        Set<Long> gardees = new HashSet<>();
        for (LigneTache t : s.taches()) {
            if (t.id() != null && (!existantes.containsKey(t.id()) || !gardees.add(t.id()))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tâche introuvable dans cette réunion.");
            }
        }
        r.corriger(s.date(), s.resume());
        r.getTaches().removeIf(t -> !gardees.contains(t.getId()));
        for (int i = 0; i < s.taches().size(); i++) {
            LigneTache t = s.taches().get(i);
            if (t.id() == null) {
                r.ajouter(t.libelle(), t.echeance()).corriger(i, t.libelle(), t.echeance());
            } else {
                existantes.get(t.id()).corriger(i, t.libelle(), t.echeance());
            }
        }
        r.getTaches().sort(Comparator.comparingInt(TacheReunion::getOrdre));
        reunions.saveAndFlush(r);
        return ReunionVue.de(r, Fuseau.aujourdhui());
    }

    /** L'encadrant supprime un compte rendu et ses tâches. */
    public void supprimer(Long encadrantId, Long reunionId) {
        reunions.delete(reunionDeLEncadrant(encadrantId, reunionId));
    }

    /** Un membre du groupe ou l'encadrant marque une tâche faite, ou de nouveau à faire. */
    public TacheVue marquer(Long utilisateurId, Long tacheId, DemandeEtat demande) {
        Utilisateur u = utilisateur(utilisateurId);
        TacheReunion t = taches.findById(tacheId).filter(x -> suit(u, x.getReunion().getProjet()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tâche introuvable."));
        if (demande == null || demande.faite() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indiquez si la tâche est faite.");
        }
        exigerAnneeActive(t.getReunion().getProjet());
        t.marquer(demande.faite(), u);
        return TacheVue.de(t, Fuseau.aujourdhui());
    }

    private Reunion reunionDeLEncadrant(Long encadrantId, Long reunionId) {
        Utilisateur encadrant = utilisateur(encadrantId);
        Reunion r = reunions.findById(reunionId).filter(x -> suit(encadrant, x.getProjet()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Réunion introuvable."));
        exigerEncadrant(r.getProjet(), encadrantId);
        exigerAnneeActive(r.getProjet());
        return r;
    }

    private Utilisateur utilisateur(Long id) {
        return utilisateurs.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    /** Suivent un projet : son encadrant et les membres de son groupe. */
    private static boolean suit(Utilisateur u, Projet p) {
        return p.getEncadrant().getId().equals(u.getId())
                || p.getGroupe().getMembres().stream().anyMatch(m -> m.getEtudiant().getId().equals(u.getId()));
    }

    private static void exigerEncadrant(Projet p, Long utilisateurId) {
        if (!p.getEncadrant().getId().equals(utilisateurId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Seul l'encadrant du projet consigne ses réunions.");
        }
    }

    private static AnneeUniversitaire exigerAnneeActive(Projet p) {
        AnneeUniversitaire annee = p.getGroupe().getAnnee();
        if (!annee.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ce projet appartient à une année universitaire close.");
        }
        return annee;
    }

    private static Saisie valider(DemandeReunion demande, Projet projet) {
        AnneeUniversitaire annee = exigerAnneeActive(projet);
        if (demande == null || demande.date() == null) {
            throw requete("Indiquez la date de la réunion.");
        }
        LocalDate date = demande.date();
        if (date.isAfter(Fuseau.aujourdhui())) {
            throw requete("Une réunion se consigne une fois tenue : sa date ne peut pas être à venir.");
        }
        if (date.isBefore(annee.getDateDebut())) {
            throw requete("La réunion doit dater de l'année universitaire " + annee.getLibelle() + ".");
        }
        String resume = demande.resume() == null ? "" : demande.resume().strip();
        if (resume.isEmpty()) {
            throw requete("Résumez la réunion.");
        }
        if (resume.length() > RESUME_MAX) {
            throw requete("Le résumé dépasse " + RESUME_MAX + " caractères.");
        }
        List<LigneTache> lignes = demande.taches() == null ? List.of() : demande.taches();
        if (lignes.size() > TACHES_MAX) {
            throw requete("Une réunion compte au plus " + TACHES_MAX + " tâches.");
        }
        return new Saisie(date, resume, lignes.stream().map(t -> tache(t, date, annee)).toList());
    }

    private static LigneTache tache(LigneTache t, LocalDate date, AnneeUniversitaire annee) {
        String libelle = t == null || t.libelle() == null ? "" : t.libelle().strip();
        if (libelle.isEmpty()) {
            throw requete("Chaque tâche a besoin d'un libellé.");
        }
        if (libelle.length() > LIBELLE_MAX) {
            throw requete("Le libellé d'une tâche dépasse " + LIBELLE_MAX + " caractères.");
        }
        LocalDate echeance = t.echeance();
        if (echeance != null && echeance.isBefore(date)) {
            throw requete("L'échéance de « " + libelle + " » précède la réunion.");
        }
        if (echeance != null && echeance.isAfter(annee.getDateFin())) {
            throw requete("L'échéance de « " + libelle + " » dépasse la fin de l'année universitaire.");
        }
        return new LigneTache(t.id(), libelle, echeance);
    }

    private static ResponseStatusException requete(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
