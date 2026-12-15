-- US-16 : soumission d'un sujet puis décision du responsable de filière (BF-03).
-- On garde qui a décidé et quand. La colonne version empêche deux responsables de décider
-- en même temps du même sujet (verrouillage optimiste).

ALTER TABLE sujet ADD COLUMN version          BIGINT                   NOT NULL DEFAULT 0;
ALTER TABLE sujet ADD COLUMN date_soumission  TIMESTAMP WITH TIME ZONE;
ALTER TABLE sujet ADD COLUMN decideur_id      BIGINT;
ALTER TABLE sujet ADD COLUMN date_decision    TIMESTAMP WITH TIME ZONE;

ALTER TABLE sujet ADD CONSTRAINT fk_sujet_decideur FOREIGN KEY (decideur_id) REFERENCES utilisateur (id);
