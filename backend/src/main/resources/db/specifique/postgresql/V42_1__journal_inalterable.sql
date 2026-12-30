-- US-55 : la base refuse elle-même de modifier, d'effacer ou de vider le journal.
-- Propre à PostgreSQL : H2 n'a pas ce langage, donc les tests automatisés ne couvrent pas ce refus.
-- Limite : le compte de l'application est propriétaire de la base et pourrait désactiver ce
-- déclencheur ; un compte séparé, avec moins de droits, est prévu à l'US-59.
CREATE FUNCTION refuser_changement_journal() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Le journal ne se modifie pas et ne s''efface pas (table %).', TG_TABLE_NAME;
END;
$$;

CREATE TRIGGER journal_action_inalterable
    BEFORE UPDATE OR DELETE OR TRUNCATE ON journal_action
    FOR EACH STATEMENT EXECUTE FUNCTION refuser_changement_journal();

CREATE TRIGGER ouverture_journal_inalterable
    BEFORE UPDATE OR DELETE OR TRUNCATE ON ouverture_journal
    FOR EACH STATEMENT EXECUTE FUNCTION refuser_changement_journal();
