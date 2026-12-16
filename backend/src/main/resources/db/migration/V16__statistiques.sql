-- US-25 : un étudiant qui n'a classé aucun sujet peut recevoir un sujet du responsable ; sa ligne
-- d'affectation est marquée « sans vœux » et n'a de moyenne que s'il en a une.
ALTER TABLE affectation ALTER COLUMN moyenne DROP NOT NULL;

ALTER TABLE affectation ADD COLUMN sans_voeux BOOLEAN NOT NULL DEFAULT FALSE;
