-- US-19 : les encadrants externes proposent des sujets d'entreprise.

-- Profil d'un compte ENCADRANT_EXTERNE, rempli par l'administrateur.
CREATE TABLE profil_externe (
    utilisateur_id  BIGINT       PRIMARY KEY,
    entreprise      VARCHAR(150) NOT NULL,
    fonction        VARCHAR(100),
    CONSTRAINT fk_profil_externe_utilisateur FOREIGN KEY (utilisateur_id) REFERENCES utilisateur (id)
);

-- Entreprise qui propose le sujet, recopiée du profil de l'auteur ; vide pour un sujet de l'INSTA.
ALTER TABLE sujet ADD COLUMN entreprise VARCHAR(150);
