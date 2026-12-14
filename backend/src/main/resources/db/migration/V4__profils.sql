-- US-11 : informations propres aux étudiants et aux enseignants.
-- Ce sont des profils liés au compte (et non des sous-classes) : le rôle d'un compte
-- peut changer, il suffit alors de remplacer son profil.

CREATE TABLE profil_etudiant (
    utilisateur_id  BIGINT      PRIMARY KEY,
    matricule       VARCHAR(30) NOT NULL,
    filiere_id      BIGINT      NOT NULL,
    CONSTRAINT uk_profil_etudiant_matricule UNIQUE (matricule),
    CONSTRAINT fk_profil_etudiant_utilisateur FOREIGN KEY (utilisateur_id) REFERENCES utilisateur (id),
    CONSTRAINT fk_profil_etudiant_filiere FOREIGN KEY (filiere_id) REFERENCES filiere (id)
);

CREATE INDEX ix_profil_etudiant_filiere ON profil_etudiant (filiere_id);

-- Enseignants (rôles ENSEIGNANT et RESPONSABLE).
CREATE TABLE profil_enseignant (
    utilisateur_id        BIGINT      PRIMARY KEY,
    grade                 VARCHAR(60),
    departement_id        BIGINT      NOT NULL,
    capacite_encadrement  INTEGER     NOT NULL DEFAULT 5,  -- nombre maximal de projets encadrés
    CONSTRAINT fk_profil_enseignant_utilisateur FOREIGN KEY (utilisateur_id) REFERENCES utilisateur (id),
    CONSTRAINT fk_profil_enseignant_departement FOREIGN KEY (departement_id) REFERENCES departement (id),
    CONSTRAINT ck_profil_enseignant_capacite CHECK (capacite_encadrement BETWEEN 0 AND 30)
);

CREATE INDEX ix_profil_enseignant_departement ON profil_enseignant (departement_id);
