CREATE TABLE webservice_sync_police_history (
    execution_id BIGINT NOT NULL,
    police VARCHAR(100) NOT NULL,
    attendue BOOLEAN NOT NULL,
    nb_controles BIGINT NOT NULL,
    nb_erreurs BIGINT NOT NULL,
    statut VARCHAR(40) NOT NULL,
    PRIMARY KEY (execution_id, police)
);
