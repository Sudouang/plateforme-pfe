-- US-76 : la trace des ajustements manuels couvre aussi le jury. Chaque ligne a un type :
--   DEPLACEMENT        une soutenance change de place (US-44) : ancienne et nouvelle place ;
--   PLACEMENT          une soutenance non placée est placée à la main (prévu pour l'US-77) : nouvelle place ;
--   REMPLACEMENT_JURE  un membre du jury est remplacé : rôle, membre sortant et membre entrant ;
--   ECHANGE_ROLES      deux membres échangent leurs rôles : les deux personnes et les deux rôles.
-- Les lignes existantes sont des déplacements.
ALTER TABLE ajustement_soutenance ADD COLUMN type VARCHAR(20) DEFAULT 'DEPLACEMENT' NOT NULL;
ALTER TABLE ajustement_soutenance ALTER COLUMN type DROP DEFAULT;

ALTER TABLE ajustement_soutenance ALTER COLUMN ancien_creneau_id DROP NOT NULL;
ALTER TABLE ajustement_soutenance ALTER COLUMN ancienne_salle_id DROP NOT NULL;
ALTER TABLE ajustement_soutenance ALTER COLUMN nouveau_creneau_id DROP NOT NULL;
ALTER TABLE ajustement_soutenance ALTER COLUMN nouvelle_salle_id DROP NOT NULL;

-- role : rôle changé ; ancien_jure_id : la personne qui le tenait ; nouveau_jure_id : celle qui le
-- prend. Pour un échange, role_echange est le rôle que tenait nouveau_jure_id, et que prend
-- ancien_jure_id.
ALTER TABLE ajustement_soutenance ADD COLUMN role VARCHAR(20);
ALTER TABLE ajustement_soutenance ADD COLUMN role_echange VARCHAR(20);
ALTER TABLE ajustement_soutenance ADD COLUMN ancien_jure_id BIGINT;
ALTER TABLE ajustement_soutenance ADD COLUMN nouveau_jure_id BIGINT;

ALTER TABLE ajustement_soutenance ADD CONSTRAINT fk_ajustement_ancien_jure
    FOREIGN KEY (ancien_jure_id) REFERENCES utilisateur (id);
ALTER TABLE ajustement_soutenance ADD CONSTRAINT fk_ajustement_nouveau_jure
    FOREIGN KEY (nouveau_jure_id) REFERENCES utilisateur (id);

ALTER TABLE ajustement_soutenance ADD CONSTRAINT ck_ajustement_type CHECK (
    (type = 'DEPLACEMENT'
        AND ancien_creneau_id IS NOT NULL AND ancienne_salle_id IS NOT NULL
        AND nouveau_creneau_id IS NOT NULL AND nouvelle_salle_id IS NOT NULL
        AND role IS NULL AND role_echange IS NULL AND ancien_jure_id IS NULL AND nouveau_jure_id IS NULL)
    OR (type = 'PLACEMENT'
        AND ancien_creneau_id IS NULL AND ancienne_salle_id IS NULL
        AND nouveau_creneau_id IS NOT NULL AND nouvelle_salle_id IS NOT NULL
        AND role IS NULL AND role_echange IS NULL AND ancien_jure_id IS NULL AND nouveau_jure_id IS NULL)
    OR (type = 'REMPLACEMENT_JURE'
        AND ancien_creneau_id IS NULL AND ancienne_salle_id IS NULL
        AND nouveau_creneau_id IS NULL AND nouvelle_salle_id IS NULL
        AND role IS NOT NULL AND role_echange IS NULL
        AND ancien_jure_id IS NOT NULL AND nouveau_jure_id IS NOT NULL)
    OR (type = 'ECHANGE_ROLES'
        AND ancien_creneau_id IS NULL AND ancienne_salle_id IS NULL
        AND nouveau_creneau_id IS NULL AND nouvelle_salle_id IS NULL
        AND role IS NOT NULL AND role_echange IS NOT NULL
        AND ancien_jure_id IS NOT NULL AND nouveau_jure_id IS NOT NULL)
);
