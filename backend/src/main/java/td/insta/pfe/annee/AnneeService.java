package td.insta.pfe.annee;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import td.insta.pfe.annee.AnneeDtos.AnneeVue;
import td.insta.pfe.annee.AnneeDtos.DemandeAnnee;

/**
 * Années universitaires (US-13, BF-29). Une seule année est active à la fois : activer une
 * année désactive la précédente. La première année créée devient active d'elle-même.
 */
@Service
@Transactional
public class AnneeService {

    private static final Pattern LIBELLE = Pattern.compile("(\\d{4})-(\\d{4})");

    private final AnneeUniversitaireRepository annees;

    public AnneeService(AnneeUniversitaireRepository annees) {
        this.annees = annees;
    }

    @Transactional(readOnly = true)
    public List<AnneeVue> lister() {
        return annees.findAllByOrderByDateDebutDesc().stream().map(AnneeVue::de).toList();
    }

    @Transactional(readOnly = true)
    public Optional<AnneeVue> active() {
        return annees.findByActiveTrue().map(AnneeVue::de);
    }

    public AnneeVue creer(DemandeAnnee d) {
        String libelle = d.libelle().trim();
        if (annees.existsByLibelle(libelle)) {
            throw conflit("L'année " + libelle + " existe déjà.");
        }
        verifier(libelle, d.dateDebut(), d.dateFin(), -1L);
        AnneeUniversitaire a = annees.save(new AnneeUniversitaire(libelle, d.dateDebut(), d.dateFin()));
        if (annees.findByActiveTrue().isEmpty()) {
            a.activer();
        }
        return AnneeVue.de(a);
    }

    public AnneeVue modifier(Long id, DemandeAnnee d) {
        AnneeUniversitaire a = modifiable(annees.verrouiller(id));
        String libelle = d.libelle().trim();
        if (annees.existsByLibelleAndIdNot(libelle, id)) {
            throw conflit("L'année " + libelle + " existe déjà.");
        }
        verifier(libelle, d.dateDebut(), d.dateFin(), id);
        a.modifier(libelle, d.dateDebut(), d.dateFin());
        return AnneeVue.de(a);
    }

    /** Rend cette année active ; l'année active jusque-là ne l'est plus. */
    public AnneeVue activer(Long id) {
        // Toutes les années d'abord : deux activations, ou un archivage, passent l'un après l'autre (US-54).
        List<AnneeUniversitaire> toutes = annees.verrouillerToutes();
        AnneeUniversitaire a = modifiable(toutes.stream().filter(x -> x.getId().equals(id)).findFirst());
        if (!a.isActive()) {
            toutes.stream().filter(AnneeUniversitaire::isActive).findFirst().ifPresent(precedente -> {
                precedente.desactiver();
                // Écrit tout de suite : sinon la contrainte d'unicité verrait deux années actives.
                annees.flush();
            });
            a.activer();
        }
        return AnneeVue.de(a);
    }

    private void verifier(String libelle, LocalDate debut, LocalDate fin, Long id) {
        Matcher m = LIBELLE.matcher(libelle);
        if (!m.matches() || Integer.parseInt(m.group(2)) != Integer.parseInt(m.group(1)) + 1) {
            throw invalide("Le libellé doit avoir la forme 2025-2026 : deux années qui se suivent.");
        }
        if (!fin.isAfter(debut)) {
            throw invalide("La date de fin doit suivre la date de début.");
        }
        int premiere = Integer.parseInt(m.group(1));
        LocalDate min = LocalDate.of(premiere, 1, 1);
        LocalDate max = LocalDate.of(premiere + 1, 12, 31);
        if (debut.isBefore(min) || fin.isAfter(max)) {
            throw invalide("Pour l'année " + libelle + ", les dates doivent tomber entre le 1er janvier "
                    + premiere + " et le 31 décembre " + (premiere + 1) + ".");
        }
        List<AnneeUniversitaire> chevauchees = annees.chevauchant(id, debut, fin);
        if (!chevauchees.isEmpty()) {
            throw conflit("Ces dates chevauchent l'année " + chevauchees.getFirst().getLibelle() + ".");
        }
    }

    /** Une année archivée ne se modifie plus et ne redevient jamais active (US-54). */
    private static AnneeUniversitaire modifiable(Optional<AnneeUniversitaire> trouvee) {
        AnneeUniversitaire a = trouvee.orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Année universitaire introuvable."));
        if (a.isArchivee()) {
            throw new AnneeArchiveeException(a.getLibelle());
        }
        return a;
    }

    private static ResponseStatusException conflit(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException invalide(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
