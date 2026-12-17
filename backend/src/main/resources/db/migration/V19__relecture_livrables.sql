-- US-29 : l'encadrant relit chaque version d'un livrable et la marque « à revoir » (avec un
-- commentaire obligatoire) ou « validée » (commentaire facultatif). Une version déposée attend
-- sa relecture ; seule la dernière version d'un jalon peut encore changer de statut.

ALTER TABLE livrable ADD COLUMN statut VARCHAR(12) DEFAULT 'EN_ATTENTE' NOT NULL;
ALTER TABLE livrable ADD COLUMN commentaire VARCHAR(2000);
ALTER TABLE livrable ADD COLUMN relu_par BIGINT;
ALTER TABLE livrable ADD COLUMN relu_le TIMESTAMP WITH TIME ZONE;

ALTER TABLE livrable ADD CONSTRAINT fk_livrable_relu_par FOREIGN KEY (relu_par) REFERENCES utilisateur (id);
ALTER TABLE livrable ADD CONSTRAINT ck_livrable_statut CHECK (statut IN ('EN_ATTENTE', 'A_REVOIR', 'VALIDE'));
ALTER TABLE livrable ADD CONSTRAINT ck_livrable_relecture CHECK (
    (statut = 'EN_ATTENTE' AND relu_par IS NULL AND relu_le IS NULL AND commentaire IS NULL)
    OR (statut = 'VALIDE' AND relu_par IS NOT NULL AND relu_le IS NOT NULL)
    OR (statut = 'A_REVOIR' AND relu_par IS NOT NULL AND relu_le IS NOT NULL AND commentaire IS NOT NULL));
