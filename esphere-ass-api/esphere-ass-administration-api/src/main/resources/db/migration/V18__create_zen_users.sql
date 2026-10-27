-- =============================================================
-- V18__create_zen_users.sql
-- Oracle 11g : pas d'IDENTITY — séquence utilisée explicitement
-- Flyway tourne sous ADMINBIO2, objets créés dans ORASSADM
-- =============================================================

DECLARE
    v_count NUMBER;
BEGIN

    -- ── 1. SEQUENCE ──────────────────────────────────────────────
    SELECT COUNT(*) INTO v_count
    FROM all_sequences
    WHERE sequence_name  = 'SEQ_ZEN_USERS'
    AND   sequence_owner = 'ORASSADM';

    IF v_count = 0 THEN
        EXECUTE IMMEDIATE
            'CREATE SEQUENCE ORASSADM.SEQ_ZEN_USERS
             START WITH 1 INCREMENT BY 1 NOCACHE NOCYCLE';
    END IF;

    -- ── 2. TABLE ZEN_USERS ───────────────────────────────────────
    SELECT COUNT(*) INTO v_count
    FROM all_tables
    WHERE table_name = 'ZEN_USERS'
    AND   owner      = 'ORASSADM';

    IF v_count = 0 THEN
        EXECUTE IMMEDIATE '
            CREATE TABLE ORASSADM.ZEN_USERS (
                ID                 NUMBER(10)    NOT NULL,
                USERNAME           VARCHAR2(30)  NOT NULL,
                PASSWORD_HASH      VARCHAR2(255),
                NOM_COMPLET        VARCHAR2(100),
                EMAIL              VARCHAR2(100),
                GSM                VARCHAR2(20),
                CODE_AGENCE        NUMBER(5),
                CODE_PROFIL        NUMBER(6),
                LANGUE             VARCHAR2(3)   DEFAULT ''FR'',
                IS_ACTIVE          NUMBER(1)     DEFAULT 1 NOT NULL,
                IS_ORACLE_MIGRATED NUMBER(1)     DEFAULT 0 NOT NULL,
                FIRST_LOGIN_AT     DATE,
                LAST_LOGIN_AT      DATE,
                CREATED_AT         DATE          DEFAULT SYSDATE NOT NULL,
                UPDATED_AT         DATE          DEFAULT SYSDATE NOT NULL,
                CONSTRAINT PK_ZEN_USERS          PRIMARY KEY (ID),
                CONSTRAINT UK_ZEN_USERS_USERNAME  UNIQUE (USERNAME),
                CONSTRAINT CK_ZEN_USERS_ACTIVE    CHECK (IS_ACTIVE IN (0,1)),
                CONSTRAINT CK_ZEN_USERS_MIGRATED  CHECK (IS_ORACLE_MIGRATED IN (0,1))
            )';
    END IF;

    -- ── 3. Supprimer les triggers invalides (essais précédents) ──
    -- Oracle 11g : les triggers créés avec ORA-24344 restent invalides
    -- et bloquent tout INSERT avec ORA-04098.
    -- L'ID est fourni via NEXTVAL explicitement, pas besoin de trigger.
    BEGIN
        EXECUTE IMMEDIATE 'DROP TRIGGER ORASSADM.TRG_ZEN_USERS_ID';
    EXCEPTION WHEN OTHERS THEN NULL;
    END;

    BEGIN
        EXECUTE IMMEDIATE 'DROP TRIGGER ORASSADM.TRG_ZEN_USERS_UPDATED_AT';
    EXCEPTION WHEN OTHERS THEN NULL;
    END;

    -- ── 4. INDEX EMAIL ───────────────────────────────────────────
    SELECT COUNT(*) INTO v_count
    FROM all_indexes
    WHERE index_name  = 'IDX_ZEN_USERS_EMAIL'
    AND   table_owner = 'ORASSADM';

    IF v_count = 0 THEN
        EXECUTE IMMEDIATE
            'CREATE INDEX ORASSADM.IDX_ZEN_USERS_EMAIL
             ON ORASSADM.ZEN_USERS (EMAIL)';
    END IF;

    -- ── 5. INDEX CODE_AGENCE ─────────────────────────────────────
    SELECT COUNT(*) INTO v_count
    FROM all_indexes
    WHERE index_name  = 'IDX_ZEN_USERS_AGENCE'
    AND   table_owner = 'ORASSADM';

    IF v_count = 0 THEN
        EXECUTE IMMEDIATE
            'CREATE INDEX ORASSADM.IDX_ZEN_USERS_AGENCE
             ON ORASSADM.ZEN_USERS (CODE_AGENCE)';
    END IF;

    -- ── 6. Pre-remplissage depuis POSTE_TRAVAIL ──────────────────
    -- ID = ORASSADM.SEQ_ZEN_USERS.NEXTVAL (explicite, Oracle 11g)
    EXECUTE IMMEDIATE
        'SELECT COUNT(*) FROM ORASSADM.ZEN_USERS'
        INTO v_count;

    IF v_count = 0 THEN
        EXECUTE IMMEDIATE '
            INSERT INTO ORASSADM.ZEN_USERS (
                ID, USERNAME, NOM_COMPLET, EMAIL, GSM,
                CODE_AGENCE, CODE_PROFIL, LANGUE,
                IS_ACTIVE, IS_ORACLE_MIGRATED,
                CREATED_AT, UPDATED_AT
            )
            SELECT
                ORASSADM.SEQ_ZEN_USERS.NEXTVAL,
                UPPER(PT.NOM_UTIL),
                PT.NOMIMPAT,
                PT.MAILUSER,
                TO_CHAR(PT.GSM_USER),
                PT.CODEINTE,
                PT.CODPROPR,
                NVL(PT.CODELANG, ''FR''),
                CASE WHEN PT.OUSISUSI = ''O'' THEN 1 ELSE 0 END,
                0,
                SYSDATE,
                SYSDATE
            FROM ORASSADM.POSTE_TRAVAIL PT';
    END IF;

END;
