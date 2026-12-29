-- US-54 : une année archivée ne se modifie plus. L'archivage est définitif : il garde sa date et son
-- auteur. La base refuse elle-même une année à la fois active et archivée.
ALTER TABLE annee_universitaire ADD COLUMN archivee_le TIMESTAMP WITH TIME ZONE;
ALTER TABLE annee_universitaire ADD COLUMN archivee_par_id BIGINT;
ALTER TABLE annee_universitaire ADD CONSTRAINT fk_annee_archivee_par
    FOREIGN KEY (archivee_par_id) REFERENCES utilisateur (id);
ALTER TABLE annee_universitaire ADD CONSTRAINT ck_annee_archivage CHECK (
    (archivee_le IS NULL AND archivee_par_id IS NULL)
    OR (archivee_le IS NOT NULL AND archivee_par_id IS NOT NULL AND active IS NULL));
