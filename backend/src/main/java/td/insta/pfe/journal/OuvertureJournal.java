package td.insta.pfe.journal;

import java.time.Instant;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import td.insta.pfe.annee.HorsAnnee;

/** Le début du journal (US-55), écrit une fois par la migration : les actions plus anciennes n'y sont pas. */
@Entity
@Immutable
@HorsAnnee
@Table(name = "ouverture_journal")
public class OuvertureJournal {

    @Id
    private Integer id;

    @Column(name = "ouvert_le", nullable = false)
    private Instant ouvertLe;

    protected OuvertureJournal() {
        // requis par JPA
    }

    public Instant getOuvertLe() {
        return ouvertLe;
    }
}
