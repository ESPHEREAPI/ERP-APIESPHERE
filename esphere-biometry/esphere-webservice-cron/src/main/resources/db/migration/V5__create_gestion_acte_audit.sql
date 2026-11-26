CREATE TABLE gestion_acte_audit (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    date_action DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    operateur VARCHAR(100) NOT NULL,
    type_acte VARCHAR(20) NOT NULL,
    dossier_id INT NOT NULL,
    ligne_id INT NOT NULL,
    action VARCHAR(20) NOT NULL,
    motif VARCHAR(500),
    avant TEXT NOT NULL,
    apres TEXT NOT NULL,
    INDEX idx_gestion_acte_dossier (type_acte, dossier_id, id)
);
