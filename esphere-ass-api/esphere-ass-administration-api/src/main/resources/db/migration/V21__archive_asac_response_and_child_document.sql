-- Les anciennes productions restent lisibles ; les nouvelles réponses sont archivées intégralement.
ALTER TABLE ZEN_PRODUCTION_PAYLOAD ADD (ASAC_RESPONSE_JSON CLOB);
ALTER TABLE ZEN_CERTIFICATES_PAYLOAD ADD (CHILD_DOCUMENT_BYTES BLOB);
