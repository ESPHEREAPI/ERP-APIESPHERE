-- Ajout des colonnes de detail : creations, mises a jour, desactivations, liste traitees
ALTER TABLE webservice_sync_history
    ADD COLUMN nb_creations   INT          NULL AFTER nb_echecs,
    ADD COLUMN nb_mis_a_jour  INT          NULL AFTER nb_creations,
    ADD COLUMN nb_desactives  INT          NULL AFTER nb_mis_a_jour,
    ADD COLUMN details_traites LONGTEXT    NULL AFTER details_echecs;
