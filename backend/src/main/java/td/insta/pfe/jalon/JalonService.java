package td.insta.pfe.jalon;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.Fuseau;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.jalon.EvenementsJalons.AvisJalons;
import td.insta.pfe.jalon.EvenementsJalons.Changement;
import td.insta.pfe.jalon.EvenementsJalons.LigneCalendrier;
import td.insta.pfe.jalon.JalonDtos.JalonVue;
import td.insta.pfe.jalon.JalonDtos.Jalons;
import td.insta.pfe.jalon.JalonDtos.JalonsFiliere;
import td.insta.pfe.jalon.JalonDtos.LigneJalon;
import td.insta.pfe.jalon.JalonDtos.MesJalons;
import td.insta.pfe.jalon.JalonDtos.ProjetSuivi;
import td.insta.pfe.jalon.JalonDtos.SuiviFiliere;
import td.insta.pfe.livrable.LivrableDtos.LivrableVue;
import td.insta.pfe.livrable.LivrableRepository;
import td.insta.pfe.projet.AnciensEtudiants;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.structure.Filiere;
import td.insta.pfe.structure.PerimetreFilieres;
import td.insta.pfe.utilisateur.Role;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.utilisateur.UtilisateurRepository;

/**
 * Jalons de l'année par filière (US-26). Le responsable de la filière (ou l'administrateur) part
 * des quatre jalons proposés, les renomme, en retire ou en ajoute. Les dates tombent dans l'année
 * universitaire active et se suivent strictement ; une date déjà passée ne peut plus être avancée
 * et une nouvelle date ne peut pas être passée. Étudiants et encadrants de la filière sont prévenus
 * de chaque changement. Tous les projets de la filière suivent ces jalons, même ceux créés après.
 */
@Service
@Transactional
public class JalonService {

    /** Les jalons du cahier des charges, proposés à une filière qui n'en a pas encore. */
    public static final List<String> PROPOSES = List.of("Cahier des charges", "Conception",
            "Rapport intermédiaire", "Rapport final");

    static final int MAX = 12;

    private final JalonRepository jalons;
    private final LivrableRepository livrables;
    private final ProjetRepository projets;
    private final ProfilEtudiantRepository profils;
    private final AnciensEtudiants anciens;
    private final GroupeRepository groupes;
    private final PerimetreFilieres perimetre;
    private final AnneeUniversitaireRepository annees;
    private final UtilisateurRepository utilisateurs;
    private final ApplicationEventPublisher evenements;

    public JalonService(JalonRepository jalons, LivrableRepository livrables, ProjetRepository projets, ProfilEtudiantRepository profils,
            AnciensEtudiants anciens,
            GroupeRepository groupes, PerimetreFilieres perimetre, AnneeUniversitaireRepository annees,
            UtilisateurRepository utilisateurs, ApplicationEventPublisher evenements) {
        this.jalons = jalons;
        this.livrables = livrables;
        this.projets = projets;
        this.profils = profils;
        this.anciens = anciens;
        this.groupes = groupes;
        this.perimetre = perimetre;
        this.annees = annees;
        this.utilisateurs = utilisateurs;
        this.evenements = evenements;
    }

    @Transactional(readOnly = true)
    public Jalons jalons(Long utilisateurId) {
        AnneeUniversitaire annee = anneeActive();
        return new Jalons(annee.getLibelle(), annee.getDateDebut(), annee.getDateFin(), PROPOSES,
                vues(perimetre.de(utilisateurId), annee));
    }

    public JalonsFiliere definir(Long utilisateurId, Long filiereId, List<LigneJalon> demande) {
        AnneeUniversitaire annee = anneeActive();
        Filiere filiere = perimetre.filiere(utilisateurId, filiereId);
        List<Jalon> actuels = jalons.findByFiliereIdAndAnneeIdOrderByDateLimiteAscIdAsc(filiereId, annee.getId());
        Map<Long, Jalon> parId = new HashMap<>();
        actuels.forEach(j -> parId.put(j.getId(), j));
        List<LigneJalon> lignes = demande.stream()
                .map(l -> new LigneJalon(l.id(), l.nom().trim(), l.dateLimite())).toList();
        verifier(lignes, parId, annee);

        Utilisateur auteur = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        Set<Long> gardes = new HashSet<>();
        List<LigneCalendrier> calendrier = new ArrayList<>();
        for (LigneJalon l : lignes) {
            Jalon j = l.id() == null ? null : parId.get(l.id());
            Changement changement = null;
            if (j == null) {
                jalons.save(new Jalon(filiere, annee, l.nom(), l.dateLimite(), auteur));
                changement = Changement.NOUVEAU;
            } else {
                gardes.add(j.getId());
                if (!j.getNom().equals(l.nom()) || !j.getDateLimite().equals(l.dateLimite())) {
                    j.modifier(l.nom(), l.dateLimite(), auteur);
                    changement = Changement.MODIFIE;
                }
            }
            calendrier.add(new LigneCalendrier(l.nom(), l.dateLimite(), changement));
        }
        List<Jalon> retires = actuels.stream().filter(j -> !gardes.contains(j.getId())).toList();
        refuserSiLivrables(retires);
        List<String> supprimes = retires.stream().map(Jalon::getNom).toList();
        retires.forEach(jalons::delete);
        jalons.flush();

        if (!supprimes.isEmpty() || calendrier.stream().anyMatch(c -> c.changement() != null)) {
            prevenir(filiere, annee, actuels.isEmpty(), calendrier, supprimes);
        }
        return vues(List.of(filiere), annee).getFirst();
    }

    /** US-27 : un jalon qui a reçu des livrables ne peut plus être supprimé. */
    private void refuserSiLivrables(List<Jalon> retires) {
        if (retires.isEmpty()) {
            return;
        }
        List<Long> avecLivrables = livrables.jalonsAvecLivrables(retires.stream().map(Jalon::getId).toList());
        retires.stream().filter(j -> avecLivrables.contains(j.getId())).findFirst().ifPresent(j -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Le jalon « " + j.getNom()
                    + " » a déjà reçu des livrables : il ne peut plus être supprimé, mais reste modifiable.");
        });
    }

    private static void verifier(List<LigneJalon> lignes, Map<Long, Jalon> parId, AnneeUniversitaire annee) {
        if (lignes.size() > MAX) {
            throw requete("Une filière compte au plus " + MAX + " jalons.");
        }
        LocalDate aujourdhui = Fuseau.aujourdhui();
        Set<String> noms = new HashSet<>();
        Set<Long> ids = new HashSet<>();
        LigneJalon precedent = null;
        for (LigneJalon l : lignes) {
            if (l.id() != null && (!parId.containsKey(l.id()) || !ids.add(l.id()))) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Jalon introuvable.");
            }
            if (!noms.add(l.nom().toLowerCase(Locale.ROOT))) {
                throw requete("Deux jalons portent le nom « " + l.nom() + " ».");
            }
            LocalDate date = l.dateLimite();
            if (date.isBefore(annee.getDateDebut()) || date.isAfter(annee.getDateFin())) {
                throw requete("La date du jalon « " + l.nom() + " » doit tomber dans l'année " + annee.getLibelle()
                        + ", du " + Formats.date(annee.getDateDebut()) + " au " + Formats.date(annee.getDateFin())
                        + ".");
            }
            Jalon actuel = l.id() == null ? null : parId.get(l.id());
            boolean dateChangee = actuel == null || !actuel.getDateLimite().equals(date);
            if (dateChangee && date.isBefore(aujourdhui)) {
                throw requete(actuel == null
                        ? "La date du jalon « " + l.nom() + " » est déjà passée."
                        : "La date du jalon « " + l.nom() + " » ne peut pas être fixée dans le passé.");
            }
            if (precedent != null && !date.isAfter(precedent.dateLimite())) {
                throw requete("Les jalons se suivent : « " + l.nom() + " » doit tomber après « " + precedent.nom()
                        + " » (" + Formats.date(precedent.dateLimite()) + ").");
            }
            precedent = l;
        }
    }

    /** Étudiants de la filière et encadrants de ses projets reçoivent le nouveau calendrier. */
    private void prevenir(Filiere filiere, AnneeUniversitaire annee, boolean premiere, List<LigneCalendrier> calendrier,
            List<String> supprimes) {
        Set<Long> retires = anciens.retires(filiere.getId(), annee);
        for (ProfilEtudiant p : profils.findByFiliereId(filiere.getId())) {
            Utilisateur e = p.getUtilisateur();
            if (e.isActif() && !retires.contains(p.getId())) {
                evenements.publishEvent(new AvisJalons(e.getEmail(), e.getPrenom(), false, filiere.getCode(),
                        annee.getLibelle(), premiere, calendrier, supprimes));
            }
        }
        Map<Long, Utilisateur> encadrants = new LinkedHashMap<>();
        projets.deLaFiliere(filiere.getId(), annee.getId())
                .forEach(p -> encadrants.putIfAbsent(p.getEncadrant().getId(), p.getEncadrant()));
        encadrants.values().stream().filter(Utilisateur::isActif)
                .forEach(e -> evenements.publishEvent(new AvisJalons(e.getEmail(), e.getPrenom(), true,
                        filiere.getCode(), annee.getLibelle(), premiere, calendrier, supprimes)));
    }

    /** Jalons de la filière de l'étudiant, ou des filières des projets que l'encadrant suit. */
    @Transactional(readOnly = true)
    public MesJalons mesJalons(Long utilisateurId) {
        AnneeUniversitaire annee = anneeActive();
        Utilisateur u = utilisateurs.findById(utilisateurId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        Map<Long, Filiere> filieres = new LinkedHashMap<>();
        Map<Long, List<Projet>> parFiliere = new HashMap<>();
        if (u.getRole() == Role.ETUDIANT) {
            // US-80 : un étudiant qui a déjà soutenu n'a pas de jalons cette année.
            profils.findById(utilisateurId).filter(p -> anciens.retireDepuis(p, annee).isEmpty()).ifPresent(p -> {
                List<Projet> sien = groupes.deLEtudiant(utilisateurId, annee.getId())
                        .flatMap(g -> projets.findByGroupeId(g.getId())).stream().toList();
                filieres.put(p.getFiliere().getId(), p.getFiliere());
                parFiliere.put(p.getFiliere().getId(), sien);
            });
        } else {
            projets.encadresPar(utilisateurId, annee.getId()).stream()
                    .sorted(Comparator.comparing((Projet p) -> p.getGroupe().getFiliere().getCode())
                            .thenComparing(p -> p.getSujet().getTitre()))
                    .forEach(p -> {
                        Filiere f = p.getGroupe().getFiliere();
                        filieres.putIfAbsent(f.getId(), f);
                        parFiliere.computeIfAbsent(f.getId(), id -> new ArrayList<>()).add(p);
                    });
        }
        List<Long> ids = parFiliere.values().stream().flatMap(List::stream).map(Projet::getId).toList();
        Map<Long, List<LivrableVue>> deposes = ids.isEmpty() ? Map.of()
                : livrables.findByProjetIdInOrderByJalonDateLimiteAscVersionDesc(ids).stream()
                        .collect(Collectors.groupingBy(l -> l.getProjet().getId(),
                                Collectors.mapping(LivrableVue::de, Collectors.toList())));
        Map<Long, List<JalonVue>> calendriers = calendriers(filieres.keySet(), annee);
        return new MesJalons(annee.getLibelle(), filieres.values().stream()
                .map(f -> new SuiviFiliere(f.getCode(), f.getNom(), calendriers.getOrDefault(f.getId(), List.of()),
                        parFiliere.get(f.getId()).stream()
                                .map(p -> suivi(p, deposes.getOrDefault(p.getId(), List.of()))).toList()))
                .toList());
    }

    private static ProjetSuivi suivi(Projet p, List<LivrableVue> deposes) {
        String etudiants = p.getGroupe().getMembres().stream()
                .map(m -> m.getEtudiant().getPrenom() + " " + m.getEtudiant().getNom())
                .collect(Collectors.joining(" et "));
        return new ProjetSuivi(p.getId(), p.getSujet().getTitre(), etudiants, deposes, p.jourDeReprise());
    }

    private List<JalonsFiliere> vues(List<Filiere> liste, AnneeUniversitaire annee) {
        List<Jalon> tous = liste.isEmpty() ? List.of()
                : jalons.findByAnneeIdAndFiliereIdInOrderByDateLimiteAscIdAsc(annee.getId(),
                        liste.stream().map(Filiere::getId).toList());
        Map<Long, Long> nbProjets = new HashMap<>();
        projets.parFiliere(annee.getId()).forEach(l -> nbProjets.put((Long) l[0], (Long) l[1]));
        LocalDate aujourdhui = Fuseau.aujourdhui();
        return liste.stream().map(f -> {
            List<Jalon> siens = tous.stream().filter(j -> j.getFiliere().getId().equals(f.getId())).toList();
            Jalon dernier = siens.stream().max(Comparator.comparing(Jalon::getModifieLe)).orElse(null);
            return new JalonsFiliere(f.getId(), f.getCode(), f.getNom(),
                    siens.stream().map(j -> vue(j, aujourdhui)).toList(), nbProjets.getOrDefault(f.getId(), 0L),
                    dernier == null ? null
                            : dernier.getModifiePar().getPrenom() + " " + dernier.getModifiePar().getNom(),
                    dernier == null ? null : dernier.getModifieLe());
        }).toList();
    }

    private Map<Long, List<JalonVue>> calendriers(Set<Long> filieres, AnneeUniversitaire annee) {
        if (filieres.isEmpty()) {
            return Map.of();
        }
        LocalDate aujourdhui = Fuseau.aujourdhui();
        return jalons.findByAnneeIdAndFiliereIdInOrderByDateLimiteAscIdAsc(annee.getId(), filieres).stream()
                .collect(Collectors.groupingBy(j -> j.getFiliere().getId(), LinkedHashMap::new,
                        Collectors.mapping(j -> vue(j, aujourdhui), Collectors.toList())));
    }

    private static JalonVue vue(Jalon j, LocalDate aujourdhui) {
        return new JalonVue(j.getId(), j.getNom(), j.getDateLimite(), j.getDateLimite().isBefore(aujourdhui));
    }

    private static ResponseStatusException requete(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                "Aucune année universitaire n'est active."));
    }
}
