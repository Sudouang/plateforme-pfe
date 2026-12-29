package td.insta.pfe.annee;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * US-54 : oblige à classer ce qui s'ajoute. Une entité sans {@link LieeAAnnee} ni {@link HorsAnnee}
 * empêche déjà l'application de démarrer ; ici, une adresse qui écrit ou une requête qui échappe à
 * Hibernate fait échouer le test tant que personne n'a décidé si elle dépend d'une année.
 */
@SpringBootTest
class ClassementEcrituresTest {

    private static final Path SOURCES = Path.of("src/main/java");

    /** Ces écritures ne touchent aucune donnée d'une année : elles restent possibles après l'archivage. */
    private static final List<String> HORS_ANNEE = List.of(
            "PATCH /api/admin/departements/{id}/activation",
            "PATCH /api/admin/filieres/{id}/activation",
            "PATCH /api/admin/salles/{id}/activation",
            "PATCH /api/admin/utilisateurs/{id}/activation",
            "POST /api/admin/departements",
            "POST /api/admin/filieres",
            "POST /api/admin/salles",
            "POST /api/admin/utilisateurs",
            "POST /api/admin/utilisateurs/import",
            "POST /api/admin/utilisateurs/{id}/invitation",
            "POST /api/auth/connexion",
            "POST /api/auth/mot-de-passe",
            "POST /api/auth/mot-de-passe-oublie",
            "PUT /api/admin/departements/{id}",
            "PUT /api/admin/filieres/{id}",
            "PUT /api/admin/salles/{id}",
            "PUT /api/admin/utilisateurs/{id}",
            "PUT /api/notifications/lues",
            "PUT /api/notifications/{id}/lue",
            "PUT /api/profil/preferences",
            "PUT /api/profil/specialites");

    /** Celles-ci écrivent dans une année : la garde les refuse quand elle est archivée. */
    private static final List<String> LIEES_A_UNE_ANNEE = List.of(
            "DELETE /api/binome/invitation",
            "DELETE /api/reunions/{reunionId}",
            "DELETE /api/sujets/{id}",
            "POST /api/admin/annees",
            "POST /api/admin/annees/{id}/activation",
            "POST /api/admin/annees/{id}/archivage",
            "POST /api/affectations/{filiereId}/lancement",
            "POST /api/affectations/{filiereId}/publication",
            "POST /api/binome/invitation",
            "POST /api/binome/invitations/{id}/acceptation",
            "POST /api/binome/invitations/{id}/refus",
            "POST /api/filieres/{filiereId}/publication-resultats",
            "POST /api/livrables/jalons/{jalonId}",
            "POST /api/moyennes/{filiereId}/import",
            "POST /api/plannings/generer",
            "POST /api/plannings/retraits/{retraitId}/reprise",
            "POST /api/plannings/{planningId}/convocations",
            "POST /api/plannings/{planningId}/convocations/reprise",
            "POST /api/plannings/{planningId}/non-placees/{projetId}/placement",
            "POST /api/plannings/{planningId}/publication",
            "POST /api/plannings/{planningId}/retrait",
            "POST /api/reunions/projets/{projetId}",
            "POST /api/soutenances/{soutenanceId}/validation",
            "POST /api/soutenances/{soutenanceId}/validation/annulation",
            "POST /api/sujets",
            "POST /api/sujets/import",
            "POST /api/sujets/{id}/refus",
            "POST /api/sujets/{id}/soumission",
            "POST /api/sujets/{id}/validation",
            "PUT /api/admin/annees/{id}",
            "PUT /api/affectations/{filiereId}/etudiants/{etudiantId}",
            "PUT /api/affectations/{filiereId}/groupes/{groupeId}",
            "PUT /api/calendrier-voeux/{filiereId}",
            "PUT /api/filieres/{filiereId}/grille-evaluation",
            "PUT /api/jalons/{filiereId}",
            "PUT /api/livrables/{livrableId}/relecture",
            "PUT /api/moyennes/{filiereId}/{etudiantId}",
            "PUT /api/plannings/filieres/{filiereId}/jures",
            "PUT /api/plannings/{planningId}/soutenances/{soutenanceId}/jury/{role}",
            "PUT /api/plannings/{planningId}/soutenances/{soutenanceId}/place",
            "PUT /api/regles-binome/{filiereId}",
            "PUT /api/reunions/taches/{tacheId}",
            "PUT /api/reunions/{reunionId}",
            "PUT /api/soutenances/disponibilites",
            "PUT /api/soutenances/periodes/{filiereId}",
            "PUT /api/soutenances/{soutenanceId}/mes-notes",
            "PUT /api/sujets/{id}",
            "PUT /api/voeux");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping adresses;

    @Test
    void chaqueAdresseQuiEcritEstClassee() {
        List<String> ecritures = adresses.getHandlerMethods().keySet().stream()
                .filter(i -> i.getMethodsCondition().getMethods().stream().anyMatch(m -> m != RequestMethod.GET))
                .flatMap(ClassementEcrituresTest::adresses).sorted().toList();
        assertThat(ecritures).containsExactlyInAnyOrderElementsOf(
                Stream.concat(HORS_ANNEE.stream(), LIEES_A_UNE_ANNEE.stream()).toList());
    }

    /** Une requête groupée n'est pas annoncée par Hibernate : celles d'une année appellent la garde avant. */
    @Test
    void lesRequetesQuiEchappentAHibernateSontConnues() throws IOException {
        assertThat(fichiers("@Modifying")).containsExactlyInAnyOrder("CreneauRepository.java",
                "DisponibiliteRepository.java", "JetonMotDePasseRepository.java", "NotificationRepository.java",
                "SpecialiteRepository.java");
        assertThat(fichiers("garde\\.exiger\\(")).containsExactlyInAnyOrder("DisponibiliteService.java",
                "PeriodeService.java");
        assertThat(fichiers("JdbcTemplate|JdbcClient|createNativeQuery|nativeQuery|executeUpdate|createMutationQuery"))
                .isEmpty();
    }

    private static Stream<String> adresses(RequestMappingInfo info) {
        return info.getMethodsCondition().getMethods().stream()
                .flatMap(m -> info.getPatternValues().stream().map(a -> m + " " + a));
    }

    private static List<String> fichiers(String motif) throws IOException {
        Pattern p = Pattern.compile("^(?!\\s*\\*|import).*(" + motif + ")", Pattern.MULTILINE);
        try (Stream<Path> tous = Files.walk(SOURCES)) {
            return tous.filter(f -> f.toString().endsWith(".java")).filter(f -> p.matcher(lire(f)).find())
                    .map(f -> f.getFileName().toString()).toList();
        }
    }

    private static String lire(Path fichier) {
        try {
            return Files.readString(fichier);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
