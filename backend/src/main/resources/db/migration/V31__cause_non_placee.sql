-- US-43 : diagnostic des soutenances non placées, établi après le calcul sur le planning final.
-- cause : cause principale (CauseNonPlacement) ; repartition : nombre de créneaux de la période par
-- blocage (« ENCADRANT_INDISPONIBLE:19,JURES_INSUFFISANTS:1 »). Les deux restent vides pour un planning
-- généré avant l'US-43, dont seul le motif s'affiche. Le motif peut maintenant compter 500 caractères.
ALTER TABLE soutenance_non_placee ADD COLUMN cause VARCHAR(30);
ALTER TABLE soutenance_non_placee ADD COLUMN repartition VARCHAR(300);
ALTER TABLE soutenance_non_placee ALTER COLUMN motif SET DATA TYPE VARCHAR(500);
