package td.insta.pfe.soutenance;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import ai.timefold.solver.core.api.domain.common.PlanningId;
import ai.timefold.solver.core.api.domain.entity.PlanningEntity;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.domain.variable.PlanningVariable;
import td.insta.pfe.soutenance.ProblemePlanning.ProjetAPlacer;
import td.insta.pfe.soutenance.ScoreSouple.Engagement;

/**
 * Une soutenance à placer, telle que Timefold la modifie (US-42).
 *
 * <p>Seul le créneau peut rester vide : sans créneau, la soutenance n'est pas placée, et rien
 * d'autre ne compte pour elle. La salle, le président et le rapporteur ont toujours une valeur, ce
 * qui évite toute soutenance placée à moitié : elle est placée entièrement ou pas du tout.
 * L'examinateur ne sert que si l'encadrant est externe (H-17).
 */
@PlanningEntity
public class SoutenanceSolveur {

    @PlanningId
    private Long id;
    private ProjetAPlacer projet;
    private JureSolveur encadrant;
    private DonneesSolveur donnees;

    @PlanningVariable(allowsUnassigned = true)
    private CreneauSolveur creneau;
    @PlanningVariable
    private SalleSolveur salle;
    @PlanningVariable(valueRangeProviderRefs = "jures")
    private JureSolveur president;
    @PlanningVariable(valueRangeProviderRefs = "jures")
    private JureSolveur rapporteur;
    @PlanningVariable(valueRangeProviderRefs = "examinateurs", allowsUnassigned = true)
    private JureSolveur examinateur;

    /** Requis par Timefold pour copier la solution. */
    public SoutenanceSolveur() {
    }

    SoutenanceSolveur(ProjetAPlacer projet, JureSolveur encadrant, DonneesSolveur donnees) {
        this.id = projet.id();
        this.projet = projet;
        this.encadrant = encadrant;
        this.donnees = donnees;
    }

    /** Un examinateur seulement si l'encadrant est externe : sinon, aucune valeur possible. */
    @ValueRangeProvider(id = "examinateurs")
    public List<JureSolveur> getExaminateurs() {
        return projet.encadrantInterne() ? List.of() : donnees.jures();
    }

    boolean placee() {
        return creneau != null;
    }

    /** Les membres du jury qui siègent : encadrant interne, président, rapporteur, examinateur. */
    List<JureSolveur> membres() {
        List<JureSolveur> membres = new ArrayList<>(4);
        if (encadrant != null) {
            membres.add(encadrant);
        }
        membres.add(president);
        membres.add(rapporteur);
        if (examinateur != null) {
            membres.add(examinateur);
        }
        return membres;
    }

    /** Hors contraintes : jury incomplet d'un projet à encadrant externe (C-01, H-17). */
    boolean sansExaminateur() {
        return !projet.encadrantInterne() && examinateur == null;
    }

    /** C-02 : nombre de places tenues par une personne déjà présente dans le jury. */
    int doublons() {
        List<JureSolveur> membres = membres();
        return membres.size() - new HashSet<>(membres).size();
    }

    /** C-05 : membres non disponibles sur le créneau. */
    int indisponibles() {
        return (int) membres().stream().filter(m -> !donnees.disponible(m.getId(), creneau)).count();
    }

    /** C-03 entre filières : membres qui siègent déjà ailleurs à cette heure. */
    int prisAilleurs() {
        return (int) membres().stream().filter(m -> donnees.priseAilleurs(m.getId(), creneau)).count();
    }

    boolean sallePriseAilleurs() {
        return donnees.sallePriseAilleurs(salle, creneau);
    }

    /** C-03 dans la filière : personnes qui siègent dans les deux soutenances au même créneau. */
    int communs(SoutenanceSolveur autre) {
        Set<JureSolveur> ici = new HashSet<>(membres());
        return (int) autre.membres().stream().distinct().filter(ici::contains).count();
    }

    /** C-09 : président et rapporteur hors du domaine du sujet. */
    long horsDomaine() {
        return ScoreSouple.horsDomaine(projet.domaine(), List.of(president.specialites(), rapporteur.specialites()));
    }

    Engagement engagement() {
        return new Engagement(creneau.plage(), salle.getId());
    }

    DonneesSolveur donnees() {
        return donnees;
    }

    public Long getId() {
        return id;
    }

    ProjetAPlacer projet() {
        return projet;
    }

    public CreneauSolveur getCreneau() {
        return creneau;
    }

    public void setCreneau(CreneauSolveur creneau) {
        this.creneau = creneau;
    }

    public SalleSolveur getSalle() {
        return salle;
    }

    public void setSalle(SalleSolveur salle) {
        this.salle = salle;
    }

    public JureSolveur getPresident() {
        return president;
    }

    public void setPresident(JureSolveur president) {
        this.president = president;
    }

    public JureSolveur getRapporteur() {
        return rapporteur;
    }

    public void setRapporteur(JureSolveur rapporteur) {
        this.rapporteur = rapporteur;
    }

    public JureSolveur getExaminateur() {
        return examinateur;
    }

    public void setExaminateur(JureSolveur examinateur) {
        this.examinateur = examinateur;
    }

    JureSolveur encadrant() {
        return encadrant;
    }
}
