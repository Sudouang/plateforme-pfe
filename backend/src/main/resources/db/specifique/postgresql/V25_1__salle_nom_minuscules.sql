-- US-38, complété à l'US-39 : uk_salle_nom (V24) tient compte des majuscules, donc la base
-- accepterait « Salle A » et « salle a ». Cet index unique compare les noms en minuscules.
-- Propre à PostgreSQL : H2 n'accepte pas d'index sur une expression (voir db/specifique/h2).
CREATE UNIQUE INDEX uk_salle_nom_minuscules ON salle (LOWER(nom));
