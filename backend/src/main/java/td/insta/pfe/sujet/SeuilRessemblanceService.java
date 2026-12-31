package td.insta.pfe.sujet;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeUniversitaire;
import td.insta.pfe.annee.AnneeUniversitaireRepository;
import td.insta.pfe.journal.ActionJournal;
import td.insta.pfe.journal.Journal;
import td.insta.pfe.parametre.Parametre;
import td.insta.pfe.parametre.ParametreRepository;
import td.insta.pfe.similarite.MotsPonderes;

/**
 * Le seuil, en pour cent, à partir duquel un sujet est montré au responsable (US-57). Une seule valeur pour
 * tout l'INSTA, réglée par l'administrateur.
 */
@Service
@Transactional
public class SeuilRessemblanceService {

    static final String CLE = "sujets.seuil-ressemblance";
    /** Plus bas, presque tous les sujets d'un même domaine seraient montrés ; plus haut, des copies manqueraient. */
    static final int MINIMUM = 5;
    static final int MAXIMUM = 50;

    private final ParametreRepository parametres;
    private final AnneeUniversitaireRepository annees;
    private final Journal journal;

    SeuilRessemblanceService(ParametreRepository parametres, AnneeUniversitaireRepository annees, Journal journal) {
        this.parametres = parametres;
        this.annees = annees;
        this.journal = journal;
    }

    public record Reglage(int seuil, int conseille, int minimum, int maximum) {
    }

    @Transactional(readOnly = true)
    public Reglage reglage() {
        return reglage(enVigueur());
    }

    @Transactional(readOnly = true)
    public int enVigueur() {
        return Integer.parseInt(parametres.findById(CLE).orElseThrow().getValeur());
    }

    public Reglage regler(int seuil, Long administrateurId) {
        if (seuil < MINIMUM || seuil > MAXIMUM) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le seuil doit être compris entre " + MINIMUM + " et " + MAXIMUM + " %.");
        }
        Parametre parametre = parametres.aModifier(CLE).orElseThrow();
        String ancien = parametre.getValeur();
        String nouveau = String.valueOf(seuil);
        if (!ancien.equals(nouveau)) {
            // Chaque ligne du journal appartient à une année ; sans année active, aucun sujet n'est à valider.
            AnneeUniversitaire annee = annees.findByActiveTrue().orElseThrow(() -> new ResponseStatusException(
                    HttpStatus.CONFLICT, "Aucune année universitaire n'est active : le seuil ne se change pas."));
            parametre.setValeur(nouveau);
            parametres.flush();
            journal.noter(ActionJournal.SEUIL_SUJETS_MODIFIE, administrateurId, annee, "Toutes",
                    "Seuil des sujets à comparer", "De " + ancien + " % à " + nouveau + " %.");
        }
        return reglage(seuil);
    }

    private static Reglage reglage(int seuil) {
        return new Reglage(seuil, MotsPonderes.SEUIL_CONSEILLE, MINIMUM, MAXIMUM);
    }
}
