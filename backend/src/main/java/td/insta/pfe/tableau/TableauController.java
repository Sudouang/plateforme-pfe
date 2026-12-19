package td.insta.pfe.tableau;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import td.insta.pfe.tableau.TableauDtos.TableauEncadrant;
import td.insta.pfe.tableau.TableauDtos.TableauEtudiant;

/** Tableaux de bord (US-34 à US-37). */
@RestController
@RequestMapping("/api/tableau-de-bord")
public class TableauController {

    private final TableauEtudiantService etudiants;
    private final TableauEncadrantService encadrants;

    public TableauController(TableauEtudiantService etudiants, TableauEncadrantService encadrants) {
        this.etudiants = etudiants;
        this.encadrants = encadrants;
    }

    @GetMapping("/etudiant")
    public TableauEtudiant etudiant(@AuthenticationPrincipal Jwt jwt) {
        return etudiants.tableau(Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/encadrant")
    public TableauEncadrant encadrant(@AuthenticationPrincipal Jwt jwt) {
        return encadrants.tableau(Long.valueOf(jwt.getSubject()));
    }
}
