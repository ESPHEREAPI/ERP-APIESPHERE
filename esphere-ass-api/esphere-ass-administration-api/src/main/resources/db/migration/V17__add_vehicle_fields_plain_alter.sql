-- V17__add_vehicle_fields_plain_alter.sql
-- NO-OP : ZEN_ATTDIG_ASAC appartient au schema legacy Oracle (hors ORASSADM).
-- Les colonnes doivent etre ajoutees manuellement par le DBA via SQL*Plus ou SQL Developer.
-- Les requetes natives utilisent NULL AS cylindree / payload_capacity etc.
-- ce qui garantit la compatibilite avant que le DBA ait cree les colonnes.
SELECT 1 FROM DUAL;
