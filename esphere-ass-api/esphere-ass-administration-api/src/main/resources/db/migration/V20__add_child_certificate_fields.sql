/* 
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Other/SQLTemplate.sql to edit this template
 */
/**
 * Author:  USER01
 * Created: Sep 10, 2026
 */

-- =============================================================
-- V20__add_child_certificate_fields.sql
-- Conservation de certificate_key et child_certificate
-- =============================================================

ALTER TABLE ZEN_CERTIFICATES_PAYLOAD ADD (
    CERTIFICATE_KEY        VARCHAR2(255),

    CHILD_REFERENCE        VARCHAR2(255),
    CHILD_TYPE_CODE        VARCHAR2(100),
    CHILD_TYPE_NAME        VARCHAR2(255),

    CHILD_STATE_NAME       VARCHAR2(50),
    CHILD_STATE_LABEL      VARCHAR2(100),
    CHILD_STATE_VALID      NUMBER(1),
    CHILD_STATE_VERDICT    VARCHAR2(100),

    CHILD_DOWNLOAD_LINK    VARCHAR2(1000),
    CHILD_STARTS_AT        VARCHAR2(50),
    CHILD_ENDS_AT          VARCHAR2(50)
);

ALTER TABLE ZEN_CERTIFICATES_PAYLOAD
ADD CONSTRAINT CK_ZEN_CHILD_STATE_VALID
CHECK (
    CHILD_STATE_VALID IS NULL
    OR CHILD_STATE_VALID IN (0, 1)
);