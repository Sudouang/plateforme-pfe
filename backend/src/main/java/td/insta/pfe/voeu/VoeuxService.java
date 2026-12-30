package td.insta.pfe.voeu;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.binome.BinomeInterditRepository;
import td.insta.pfe.binome.EvenementsGroupe.BinomeForme;
import td.insta.pfe.binome.EvenementsGroupe.GroupeVaDisparaitre;
import td.insta.pfe.binome.Groupe;
import td.insta.pfe.binome.GroupeRepository;
import td.insta.pfe.commun.Formats;
import td.insta.pfe.commun.Textes;
import td.insta.pfe.compte.ProfilEtudiant;
import td.insta.pfe.compte.ProfilEtudiantRepository;
import td.insta.pfe.projet.AnciensEtudiants;
import td.insta.pfe.projet.Projet;
import td.insta.pfe.projet.ProjetRepository;
import td.insta.pfe.sujet.Sujet;
import td.insta.pfe.sujet.SujetRepository;
import td.insta.pfe.utilisateur.Utilisateur;
import td.insta.pfe.voeu.VoeuxDtos.DemandeVoeux;
import td.insta.pfe.voeu.VoeuxDtos.MesVoeux;
import td.insta.pfe.voeu.VoeuxDtos.SujetVoeu;
import td.insta.pfe.voeu.VoeuxDtos.VoeuVue;

/**
 * Vœux des groupes (BF-07, US-22). Chaque groupe classe de 1 à 5 sujets validés de sa filière,
 * de la taille du groupe : pour deux s'il est en binôme, pour un s'il est seul, ou pour deux
 * aussi quand la filière interdit les binômes (le sujet est alors réalisé seul). Les deux membres
 * d'un binôme partagent la liste ; l'autre est prévenu de chaque modification. Le groupe d'un
 * étudiant seul naît à son premier vœu. Former un binôme efface les vœux des deux étudiants : ils
 * classent ensemble des sujets pour deux.
 */
@Service
@Transactional
public class VoeuxService {

    private final ListeVoeuxRepository listes;
    private final CalendrierVoeuxRepository calendriers;
    private final GroupeRepository groupes;
    private final SujetRepository sujets;
    private final ProfilEtudiantRepository profils;
    private final AnneeUniversitaireRepository annees;
    private final BinomeInterditRepository interdits;
    private final ProjetRepository projets;
    private final AnciensEtudiants anciens;
    private final ApplicationEventPublisher evenements;

    public VoeuxService(ListeVoeuxRepository listes, CalendrierVoeuxRepository calendriers, GroupeRepository groupes,
            SujetRepository sujets, ProfilEtudiantRepository profils, AnneeUniversitaireRepository annees,
            BinomeInterditRepository interdits, ProjetRepository projets, AnciensEtudiants anciens,
            ApplicationEventPublisher evenements) {
        this.listes = listes;
        this.calendriers = calendriers;
        this.groupes = groupes;
        this.sujets = sujets;
        this.profils = profils;
        this.annees = annees;
        this.interdits = interdits;
        this.projets = projets;
        this.anciens = anciens;
        this.evenements = evenements;
    }

    /** Vœux modifiés par l'un des membres d'un binôme : l'autre en est prévenu après validation. */
    public record VoeuxModifies(String email, String prenom, String auteur, List<String> titres) {
    }

    @Transactional(readOnly = true)
    public MesVoeux etat(Long etudiantId) {
        AnneeUniversitaire annee = anneeActive();
        ProfilEtudiant profil = profil(etudiantId);
        CalendrierVoeux calendrier = calendrier(profil, annee);
        Groupe groupe = groupes.deLEtudiant(etudiantId, annee.getId()).orElse(null);
        int taille = groupe != null && groupe.estComplet() ? Groupe.TAILLE_MAX : 1;
        ListeVoeux liste = groupe == null ? null : listes.findByGroupeId(groupe.getId()).orElse(null);
        List<VoeuVue> voeux = liste == null ? List.of()
                : liste.getVoeux().stream().map(v -> new VoeuVue(v.getRang(), SujetVoeu.de(v.getSujet()))).toList();
        Projet projet = groupe == null ? null : projets.findByGroupeId(groupe.getId()).orElse(null);
        return new MesVoeux(annee.getLibelle(), profil.getFiliere().getCode(),
                calendrier == null ? null : calendrier.getDateLimite(), CalendrierVoeuxService.ouverts(calendrier),
                taille, camarade(groupe, etudiantId), liste == null ? null : liste.getVersion(), voeux,
                liste == null ? null : nomComplet(liste.getModifiePar()), liste == null ? null : liste.getModifieLe(),
                proposables(profil, annee, taille).stream().map(SujetVoeu::de).toList(),
                projet == null ? null : SujetVoeu.de(projet.getSujet()),
                projet == null ? null : projet.getAnneeOrigine(),
                anciens.retireDepuis(profil, annee).orElse(null));
    }

    public MesVoeux enregistrer(Long etudiantId, DemandeVoeux demande) {
        AnneeUniversitaire annee = anneeActive();
        ProfilEtudiant profil = profil(etudiantId);
        // US-80 : enregistrer des vœux crée un groupe ; un étudiant qui a soutenu se réinscrirait donc lui-même.
        anciens.retireDepuis(profil, annee).ifPresent(a -> {
            throw conflit(AnciensEtudiants.explication(a));
        });
        CalendrierVoeux calendrier = calendrier(profil, annee);
        if (calendrier == null) {
            throw conflit("La date limite des vœux n'est pas encore fixée pour la filière "
                    + profil.getFiliere().getCode() + " : les vœux ne sont pas encore ouverts.");
        }
        if (!CalendrierVoeuxService.ouverts(calendrier)) {
            throw conflit("La date limite des vœux (" + Formats.date(calendrier.getDateLimite())
                    + ") est passée : vos vœux sont verrouillés.");
        }
        if (demande.sujets().isEmpty()) {
            throw invalide("Classez au moins un sujet.");
        }
        if (demande.sujets().size() > ListeVoeux.MAX) {
            throw invalide("Vous pouvez classer au plus " + ListeVoeux.MAX + " sujets.");
        }
        if (new HashSet<>(demande.sujets()).size() != demande.sujets().size()) {
            throw invalide("Un même sujet ne peut figurer qu'une fois dans vos vœux.");
        }
        Utilisateur moi = profil.getUtilisateur();
        Groupe groupe = groupes.deLEtudiant(etudiantId, annee.getId())
                .orElseGet(() -> groupes.save(new Groupe(annee, profil.getFiliere(), moi)));
        if (projets.existsByGroupeIdAndReprisLeIsNotNull(groupe.getId())) {
            throw conflit("Vous reprenez votre projet d'une année précédente : vous n'avez pas de vœux à classer.");
        }
        int taille = groupe.estComplet() ? Groupe.TAILLE_MAX : 1;
        Map<Long, Sujet> permis = proposables(profil, annee, taille).stream()
                .collect(Collectors.toMap(Sujet::getId, Function.identity()));
        List<Sujet> classes = demande.sujets().stream().map(id -> {
            Sujet s = permis.get(id);
            if (s == null) {
                throw conflit("Un des sujets choisis ne peut pas figurer dans vos vœux : il n'est pas ouvert à "
                        + "votre filière cette année ou il n'est pas prévu pour " + (taille == 1
                                ? "un étudiant seul." : "un binôme."));
            }
            return s;
        }).toList();
        ListeVoeux liste = listes.findByGroupeId(groupe.getId()).orElse(null);
        if (liste == null) {
            if (demande.version() != null) {
                throw conflit("Votre groupe a changé depuis que vous avez ouvert la page et vos vœux ont été "
                        + "effacés : classez à nouveau vos sujets.");
            }
            liste = listes.save(new ListeVoeux(groupe, moi));
        } else if (demande.version() == null || demande.version() != liste.getVersion()) {
            throw conflit(liste.getModifiePar().getId().equals(etudiantId)
                    ? "Vos vœux ont été modifiés depuis un autre onglet : rechargez la page avant d'enregistrer."
                    : nomComplet(liste.getModifiePar()) + " vient de modifier vos vœux : vérifiez la nouvelle "
                            + "liste avant d'enregistrer.");
        }
        // Vider puis enregistrer avant de reclasser : les rangs et les sujets sont uniques dans la liste.
        liste.vider(moi);
        listes.saveAndFlush(liste);
        liste.classer(classes);
        listes.saveAndFlush(liste);
        Utilisateur camarade = autreMembre(groupe, etudiantId);
        if (camarade != null) {
            evenements.publishEvent(new VoeuxModifies(camarade.getEmail(), camarade.getPrenom(), nomComplet(moi),
                    classes.stream().map(Sujet::getTitre).toList()));
        }
        return etat(etudiantId);
    }

    /** Le groupe d'un étudiant seul disparaît (il rejoint un binôme) : ses vœux avec lui. */
    @EventListener
    public void groupeVaDisparaitre(GroupeVaDisparaitre e) {
        effacer(e.groupeId());
    }

    /** Un binôme se forme : ses vœux d'étudiant seul ne valent plus, ils classent ensemble. */
    @EventListener
    public void binomeForme(BinomeForme e) {
        effacer(e.groupeId());
    }

    private void effacer(Long groupeId) {
        listes.findByGroupeId(groupeId).ifPresent(l -> {
            listes.delete(l);
            listes.flush();
        });
    }

    /**
     * Sujets validés de la filière pour l'année, de la taille du groupe. Quand la filière interdit
     * les binômes, un étudiant seul peut aussi classer un sujet prévu pour deux.
     */
    private List<Sujet> proposables(ProfilEtudiant profil, AnneeUniversitaire annee, int taille) {
        boolean seulsPartout = interdits.existsByFiliereIdAndAnneeId(profil.getFiliere().getId(), annee.getId());
        return sujets.catalogue(annee.getId(), profil.getFiliere().getId()).stream()
                .filter(s -> s.getNbEtudiants() == taille || (seulsPartout && taille == 1))
                .sorted((a, b) -> Textes.normaliser(a.getTitre()).compareTo(Textes.normaliser(b.getTitre())))
                .toList();
    }

    private CalendrierVoeux calendrier(ProfilEtudiant profil, AnneeUniversitaire annee) {
        return calendriers.findByFiliereIdAndAnneeId(profil.getFiliere().getId(), annee.getId()).orElse(null);
    }

    private static String camarade(Groupe groupe, Long etudiantId) {
        Utilisateur u = groupe == null ? null : autreMembre(groupe, etudiantId);
        return u == null ? null : nomComplet(u);
    }

    private static Utilisateur autreMembre(Groupe groupe, Long etudiantId) {
        return groupe.getMembres().stream().map(m -> m.getEtudiant()).filter(u -> !u.getId().equals(etudiantId))
                .findFirst().orElse(null);
    }

    private static String nomComplet(Utilisateur u) {
        return u.getPrenom() + " " + u.getNom();
    }

    private AnneeUniversitaire anneeActive() {
        return annees.findByActiveTrue().orElseThrow(() -> conflit(
                "Aucune année universitaire n'est active : les vœux ne sont pas encore ouverts."));
    }

    private ProfilEtudiant profil(Long etudiantId) {
        return profils.findById(etudiantId).orElseThrow(() -> conflit(
                "Votre compte n'est rattaché à aucune filière : contactez l'administrateur."));
    }

    private static ResponseStatusException invalide(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
