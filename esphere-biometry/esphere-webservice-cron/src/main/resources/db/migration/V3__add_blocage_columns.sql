-- Colonnes de blocage police sur dbx45ty_adherent (idempotent)
ALTER TABLE dbx45ty_adherent
    ADD COLUMN IF NOT EXISTS bloque         TINYINT(1)   NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS bloque_par     VARCHAR(100) NULL,
    ADD COLUMN IF NOT EXISTS date_blocage   DATETIME     NULL,
    ADD COLUMN IF NOT EXISTS raison_blocage VARCHAR(500) NULL;

-- Colonnes de blocage police sur dbx45ty_ayant_droit (idempotent)
ALTER TABLE dbx45ty_ayant_droit
    ADD COLUMN IF NOT EXISTS bloque         TINYINT(1)   NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS bloque_par     VARCHAR(100) NULL,
    ADD COLUMN IF NOT EXISTS date_blocage   DATETIME     NULL,
    ADD COLUMN IF NOT EXISTS raison_blocage VARCHAR(500) NULL;

-- Index (ignoré si déjà existant)
CREATE INDEX IF NOT EXISTS idx_adherent_police_bloque    ON dbx45ty_adherent    (police, bloque);
CREATE INDEX IF NOT EXISTS idx_ayant_droit_police_bloque ON dbx45ty_ayant_droit (police, bloque);
