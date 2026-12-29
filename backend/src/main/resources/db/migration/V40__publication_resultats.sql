-- US-52 : publication des résultats d'une filière. Elle porte sur les validations en cours : chacune
-- garde l'auteur et la date de sa publication. Une validation publiée ne s'annule plus ; la base le
-- refuse aussi elle-même.
ALTER TABLE validation_notes ADD COLUMN publiee_le TIMESTAMP WITH TIME ZONE;
ALTER TABLE validation_notes ADD COLUMN publiee_par_id BIGINT;
ALTER TABLE validation_notes ADD CONSTRAINT fk_validation_publiee_par
    FOREIGN KEY (publiee_par_id) REFERENCES utilisateur (id);
ALTER TABLE validation_notes ADD CONSTRAINT ck_validation_publication CHECK (
    (publiee_le IS NULL AND publiee_par_id IS NULL)
    OR (publiee_le IS NOT NULL AND publiee_par_id IS NOT NULL AND active IS NOT NULL));
