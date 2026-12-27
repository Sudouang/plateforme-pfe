-- US-45 : publication du planning des soutenances d'une filière. Un planning publié devient
-- définitif : ses soutenances passent à l'état PLANIFIEE et il ne s'ajuste plus. La date et
-- l'auteur de la publication sont gardés sur le planning ; vides tant qu'il reste un brouillon.
ALTER TABLE planning ADD COLUMN publie_le TIMESTAMP WITH TIME ZONE;
ALTER TABLE planning ADD COLUMN publie_par_id BIGINT;
ALTER TABLE planning ADD CONSTRAINT fk_planning_publie_par FOREIGN KEY (publie_par_id) REFERENCES utilisateur (id);
