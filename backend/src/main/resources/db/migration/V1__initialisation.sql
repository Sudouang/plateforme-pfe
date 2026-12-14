-- V1 : point de départ du schéma géré par Flyway.
-- Les tables métier arrivent avec leurs user stories, une migration par évolution
-- (V2 : départements et filières, US-10 ; V3 : utilisateurs et rôles, US-11 ; ...).

CREATE TABLE parametre (
    cle    VARCHAR(100) PRIMARY KEY,
    valeur VARCHAR(500) NOT NULL
);

INSERT INTO parametre (cle, valeur) VALUES ('etablissement.nom', 'Institut National Supérieur des Sciences et Techniques d''Abéché');
INSERT INTO parametre (cle, valeur) VALUES ('etablissement.sigle', 'INSTA');
