-- US-80 : reprendre dans l'année active un projet qui n'a pas été soutenu.
-- Le projet repris est une nouvelle ligne : l'ancien projet, son groupe et son sujet ne changent pas.
ALTER TABLE projet ADD COLUMN projet_origine_id BIGINT;
ALTER TABLE projet ADD COLUMN annee_origine VARCHAR(9);
ALTER TABLE projet ADD COLUMN repris_le TIMESTAMP WITH TIME ZONE;
ALTER TABLE projet ADD COLUMN repris_par_id BIGINT;

ALTER TABLE projet ADD CONSTRAINT fk_projet_origine FOREIGN KEY (projet_origine_id) REFERENCES projet (id);
ALTER TABLE projet ADD CONSTRAINT fk_projet_repris_par FOREIGN KEY (repris_par_id) REFERENCES utilisateur (id);

-- Tout est renseigné, ou rien. Le projet d'origine peut manquer sur un projet repris : il n'est pas
-- toujours dans la plateforme. Il n'est pas unique : les deux étudiants d'un binôme peuvent revenir à part.
ALTER TABLE projet ADD CONSTRAINT ck_projet_reprise CHECK (
    (repris_le IS NULL AND repris_par_id IS NULL AND annee_origine IS NULL AND projet_origine_id IS NULL)
    OR (repris_le IS NOT NULL AND repris_par_id IS NOT NULL AND annee_origine IS NOT NULL));

CREATE INDEX ix_projet_origine ON projet (projet_origine_id);
