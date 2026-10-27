/* 
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Other/SQLTemplate.sql to edit this template
 */
/**
 * Author:  USER01
 * Created: Sep 10, 2026
 */

-- =============================================================
-- V19__add_certificate_state_details.sql
--
-- Ajoute les informations détaillées de l'état retourné par ASAC :
--   state.valid
--   state.verdict
--
-- Oracle 11g ne possède pas de type SQL BOOLEAN :
--   STATE_VALID = 1 signifie true
--   STATE_VALID = 0 signifie false
-- =============================================================

-- -------------------------------------------------------------
-- 1. Ajouter STATE_VALID si la colonne n'existe pas
-- -------------------------------------------------------------
DECLARE
    v_column_count NUMBER;
BEGIN
    SELECT COUNT(*)
      INTO v_column_count
      FROM user_tab_columns
     WHERE table_name = 'ZEN_CERTIFICATES_PAYLOAD'
       AND column_name = 'STATE_VALID';

    IF v_column_count = 0 THEN
        EXECUTE IMMEDIATE '
            ALTER TABLE ZEN_CERTIFICATES_PAYLOAD
            ADD STATE_VALID NUMBER(1)
        ';
    END IF;
END;
/

-- -------------------------------------------------------------
-- 2. Ajouter STATE_VERDICT si la colonne n'existe pas
-- -------------------------------------------------------------
DECLARE
    v_column_count NUMBER;
BEGIN
    SELECT COUNT(*)
      INTO v_column_count
      FROM user_tab_columns
     WHERE table_name = 'ZEN_CERTIFICATES_PAYLOAD'
       AND column_name = 'STATE_VERDICT';

    IF v_column_count = 0 THEN
        EXECUTE IMMEDIATE '
            ALTER TABLE ZEN_CERTIFICATES_PAYLOAD
            ADD STATE_VERDICT VARCHAR2(100)
        ';
    END IF;
END;
/

-- -------------------------------------------------------------
-- 3. Ajouter la contrainte 0/1 sur STATE_VALID
-- -------------------------------------------------------------
DECLARE
    v_constraint_count NUMBER;
BEGIN
    SELECT COUNT(*)
      INTO v_constraint_count
      FROM user_constraints
     WHERE constraint_name = 'CK_ZEN_CERT_STATE_VALID'
       AND table_name = 'ZEN_CERTIFICATES_PAYLOAD';

    IF v_constraint_count = 0 THEN
        EXECUTE IMMEDIATE '
            ALTER TABLE ZEN_CERTIFICATES_PAYLOAD
            ADD CONSTRAINT CK_ZEN_CERT_STATE_VALID
            CHECK (
                STATE_VALID IS NULL
                OR STATE_VALID IN (0, 1)
            )
        ';
    END IF;
END;
/

-- -------------------------------------------------------------
-- 4. Initialiser les anciennes lignes
--
-- Cette initialisation est une déduction fondée sur STATE_NAME :
--   active => valide
--   autre état => non valide
-- -------------------------------------------------------------
UPDATE ZEN_CERTIFICATES_PAYLOAD
   SET STATE_VALID =
       CASE
           WHEN LOWER(TRIM(STATE_NAME)) = 'active' THEN 1
           ELSE 0
       END
 WHERE STATE_VALID IS NULL;

-- Utiliser le libellé existant comme verdict pour les anciennes lignes
UPDATE ZEN_CERTIFICATES_PAYLOAD
   SET STATE_VERDICT = NVL(STATE_LABEL, STATE_NAME)
 WHERE STATE_VERDICT IS NULL;

COMMIT;