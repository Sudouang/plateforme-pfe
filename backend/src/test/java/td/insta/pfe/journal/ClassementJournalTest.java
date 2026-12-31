package td.insta.pfe.journal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import td.insta.pfe.annee.AdressesQuiEcrivent;

/**
 * US-55 : une adresse qui écrit et qui n'est classée nulle part ici fait échouer le test. Celui qui
 * l'ajoute décide si l'action est sensible, donc journalisée, ou non. {@link JournalActionsTest} vérifie
 * ensuite que chaque action du journal est bien écrite.
 */
@SpringBootTest
class ClassementJournalTest {

    private static final Map<String, Set<ActionJournal>> JOURNALISEES = Map.ofEntries(
            Map.entry("POST /api/sujets/{id}/validation", Set.of(ActionJournal.SUJET_VALIDE)),
            Map.entry("POST /api/sujets/import", Set.of(ActionJournal.SUJET_VALIDE)),
            Map.entry("POST /api/sujets/{id}/refus", Set.of(ActionJournal.SUJET_REFUSE)),
            Map.entry("PUT /api/admin/seuil-ressemblance", Set.of(ActionJournal.SEUIL_SUJETS_MODIFIE)),
            Map.entry("POST /api/affectations/{filiereId}/lancement",
                    Set.of(ActionJournal.AFFECTATION_LANCEE, ActionJournal.AFFECTATION_RELANCEE)),
            Map.entry("PUT /api/calendrier-voeux/{filiereId}", Set.of(ActionJournal.AFFECTATION_ANNULEE)),
            Map.entry("PUT /api/affectations/{filiereId}/etudiants/{etudiantId}",
                    Set.of(ActionJournal.AFFECTATION_AJUSTEE)),
            Map.entry("PUT /api/affectations/{filiereId}/groupes/{groupeId}",
                    Set.of(ActionJournal.AFFECTATION_AJUSTEE)),
            Map.entry("POST /api/affectations/{filiereId}/publication", Set.of(ActionJournal.AFFECTATION_PUBLIEE)),
            Map.entry("PUT /api/soutenances/{soutenanceId}/mes-notes", Set.of(ActionJournal.NOTES_MODIFIEES)),
            Map.entry("POST /api/soutenances/{soutenanceId}/validation", Set.of(ActionJournal.NOTES_VALIDEES)),
            Map.entry("POST /api/soutenances/{soutenanceId}/validation/annulation",
                    Set.of(ActionJournal.VALIDATION_ANNULEE)),
            Map.entry("POST /api/filieres/{filiereId}/publication-resultats",
                    Set.of(ActionJournal.RESULTATS_PUBLIES)),
            Map.entry("POST /api/reprises/{projetId}", Set.of(ActionJournal.PROJET_REPRIS)),
            Map.entry("DELETE /api/reprises/{projetId}", Set.of(ActionJournal.REPRISE_ANNULEE)),
            Map.entry("POST /api/reprises/anterieurs/{filiereId}", Set.of(ActionJournal.PROJET_ANTERIEUR_AJOUTE)),
            Map.entry("POST /api/reprises/reinscriptions/{etudiantId}", Set.of(ActionJournal.ETUDIANT_REINSCRIT)),
            Map.entry("DELETE /api/reprises/reinscriptions/{etudiantId}",
                    Set.of(ActionJournal.REINSCRIPTION_ANNULEE)),
            Map.entry("PUT /api/moyennes/{filiereId}/{etudiantId}", Set.of(ActionJournal.MOYENNE_SAISIE,
                    ActionJournal.MOYENNE_MODIFIEE, ActionJournal.MOYENNE_EFFACEE)),
            Map.entry("POST /api/moyennes/{filiereId}/import", Set.of(ActionJournal.MOYENNES_IMPORTEES)));

    /** Ni une validation, ni une affectation, ni une note ; l'archivage garde déjà son auteur et sa date. */
    private static final List<String> NON_JOURNALISEES = List.of(
            "DELETE /api/binome/invitation",
            "DELETE /api/reunions/{reunionId}",
            "DELETE /api/sujets/{id}",
            "PATCH /api/admin/departements/{id}/activation",
            "PATCH /api/admin/filieres/{id}/activation",
            "PATCH /api/admin/salles/{id}/activation",
            "PATCH /api/admin/utilisateurs/{id}/activation",
            "POST /api/admin/annees",
            "POST /api/admin/annees/{id}/activation",
            "POST /api/admin/annees/{id}/archivage",
            "POST /api/admin/departements",
            "POST /api/admin/filieres",
            "POST /api/admin/salles",
            "POST /api/admin/utilisateurs",
            "POST /api/admin/utilisateurs/import",
            "POST /api/admin/utilisateurs/{id}/invitation",
            "POST /api/auth/connexion",
            "POST /api/auth/mot-de-passe",
            "POST /api/auth/mot-de-passe-oublie",
            "POST /api/binome/invitation",
            "POST /api/binome/invitations/{id}/acceptation",
            "POST /api/binome/invitations/{id}/refus",
            "POST /api/livrables/jalons/{jalonId}",
            "POST /api/plannings/generer",
            "POST /api/plannings/retraits/{retraitId}/reprise",
            "POST /api/plannings/{planningId}/convocations",
            "POST /api/plannings/{planningId}/convocations/reprise",
            "POST /api/plannings/{planningId}/non-placees/{projetId}/placement",
            "POST /api/plannings/{planningId}/publication",
            "POST /api/plannings/{planningId}/retrait",
            "POST /api/reunions/projets/{projetId}",
            "POST /api/sujets",
            "POST /api/sujets/{id}/soumission",
            "PUT /api/admin/annees/{id}",
            "PUT /api/admin/departements/{id}",
            "PUT /api/admin/filieres/{id}",
            "PUT /api/admin/salles/{id}",
            "PUT /api/admin/utilisateurs/{id}",
            "PUT /api/filieres/{filiereId}/grille-evaluation",
            "PUT /api/jalons/{filiereId}",
            "PUT /api/livrables/{livrableId}/relecture",
            "PUT /api/notifications/lues",
            "PUT /api/notifications/{id}/lue",
            "PUT /api/plannings/filieres/{filiereId}/jures",
            "PUT /api/plannings/{planningId}/soutenances/{soutenanceId}/jury/{role}",
            "PUT /api/plannings/{planningId}/soutenances/{soutenanceId}/place",
            "PUT /api/profil/preferences",
            "PUT /api/profil/specialites",
            "PUT /api/regles-binome/{filiereId}",
            "PUT /api/reunions/taches/{tacheId}",
            "PUT /api/reunions/{reunionId}",
            "PUT /api/soutenances/disponibilites",
            "PUT /api/soutenances/periodes/{filiereId}",
            "PUT /api/sujets/{id}",
            "PUT /api/voeux");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping adresses;

    @Autowired
    private Journal journal;

    @Test
    void chaqueAdresseQuiEcritEstJournaliseeOuNon() {
        assertThat(AdressesQuiEcrivent.de(adresses)).containsExactlyInAnyOrderElementsOf(
                Stream.concat(JOURNALISEES.keySet().stream(), NON_JOURNALISEES.stream()).toList());
    }

    @Test
    void chaqueActionDuJournalVientDUneAdresse() {
        assertThat(JOURNALISEES.values().stream().flatMap(Set::stream).distinct())
                .containsExactlyInAnyOrder(ActionJournal.values());
    }

    /** Hors d'une transaction, la ligne pourrait rester sans son action : l'appel est refusé. */
    @Test
    void leJournalExigeLaTransactionDeLAction() {
        assertThatThrownBy(() -> journal.noter(ActionJournal.SUJET_VALIDE, 1L, null, "GL", "Sujet", null))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void unTexteTropLongEstCoupeSansBloquerLAction() {
        assertThat(LigneJournal.couper("abcdef", 4)).isEqualTo("abc…");
        assertThat(LigneJournal.couper("abcd", 4)).isEqualTo("abcd");
        assertThat(LigneJournal.couper(null, 4)).isNull();
    }
}
