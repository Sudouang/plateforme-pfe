-- Équivalent, pour la base H2 des tests, de l'index unique sur LOWER(nom) de PostgreSQL
-- (db/specifique/postgresql/V25_1) : H2 n'accepte pas d'index sur une expression, mais accepte
-- une colonne calculée. Hibernate ne la connaît pas et ne l'écrit jamais.
ALTER TABLE salle ADD COLUMN nom_minuscules VARCHAR(100) GENERATED ALWAYS AS (LOWER(nom));
CREATE UNIQUE INDEX uk_salle_nom_minuscules ON salle (nom_minuscules);
