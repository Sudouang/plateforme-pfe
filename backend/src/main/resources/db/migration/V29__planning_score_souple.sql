-- US-42 : contraintes souples C-07 à C-10 du planning, calculées de la même façon pour le glouton et
-- pour Timefold (avant pondération), et leur total pondéré par les poids H-20. Vides pour un planning
-- généré avant l'US-42. duree_ms compte désormais toute la génération : lecture, calcul et
-- enregistrement.
ALTER TABLE planning ADD COLUMN penalite_equilibre  BIGINT;
ALTER TABLE planning ADD COLUMN penalite_trous      BIGINT;
ALTER TABLE planning ADD COLUMN penalite_specialite BIGINT;
ALTER TABLE planning ADD COLUMN penalite_salles     BIGINT;
ALTER TABLE planning ADD COLUMN score_souple        BIGINT;
