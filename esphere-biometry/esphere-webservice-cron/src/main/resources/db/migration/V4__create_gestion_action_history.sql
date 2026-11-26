-- Historique des actions manuelles de gestion (blocage police, désactivation individuelle)
CREATE TABLE IF NOT EXISTS gestion_action_history (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    type_action     VARCHAR(40)  NOT NULL COMMENT 'BLOCAGE_POLICE | DEBLOCAGE_POLICE | DESACTIVATION_ADHERENT | REACTIVATION_ADHERENT',
    operateur       VARCHAR(100) NOT NULL COMMENT 'Login de l administrateur ayant effectue l action',
    police          VARCHAR(50)  NULL     COMMENT 'Numero de police concernee (blocage/deblocage)',
    code_adherent   VARCHAR(50)  NULL     COMMENT 'Code adherent concerne (action individuelle)',
    raison          VARCHAR(500) NULL,
    nb_adherents    INT          NULL     COMMENT 'Nombre d adherents touches',
    nb_ayants_droit INT          NULL     COMMENT 'Nombre d ayants droit touches',
    date_action     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    succes          TINYINT(1)   NOT NULL DEFAULT 1
);

CREATE INDEX idx_gestion_action_police      ON gestion_action_history (police);
CREATE INDEX idx_gestion_action_operateur   ON gestion_action_history (operateur);
CREATE INDEX idx_gestion_action_date        ON gestion_action_history (date_action);
CREATE INDEX idx_gestion_action_type        ON gestion_action_history (type_action);
