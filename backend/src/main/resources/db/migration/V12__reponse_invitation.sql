-- US-21 : l'étudiant invité accepte ou refuse l'invitation ; un refus peut porter un motif,
-- transmis à l'auteur de l'invitation.

ALTER TABLE invitation_binome ADD COLUMN motif_refus VARCHAR(500);

ALTER TABLE invitation_binome ADD CONSTRAINT ck_invitation_motif
    CHECK (motif_refus IS NULL OR statut = 'REFUSEE');
