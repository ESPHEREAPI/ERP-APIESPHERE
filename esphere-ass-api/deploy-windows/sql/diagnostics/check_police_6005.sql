-- Diagnostic de lecture uniquement (pas de création ni suppression d'objet).
-- 1. Dans la vue actuelle, numéro exact :
SELECT NUMERO_DE_POLICE, IMMATRICULATION_DU_VEHICULE
FROM ORASSADM.ZEN_ATTDIG_ASAC
WHERE NUMERO_DE_POLICE = '6005-1010003093-6';

-- 2. Vérifier les lignes sources et les filtres de la vue pour cette police :
SELECT numeaven, codecate, sortquit, MIN(datecomp) min_datecomp,
       MAX(datecomp) max_datecomp, COUNT(*) nombre_lignes
FROM ORASSADM.v_ch_affaire_garantie
WHERE codeinte = 6005 AND numepoli = 1010003093 AND numeaven = 6
GROUP BY numeaven, codecate, sortquit;

-- 3. À lancer uniquement APRÈS création de la vue de recherche par le DBA.
-- Ce SELECT complet doit être mesuré, pas seulement un COUNT(*) qui peut
-- éviter l'évaluation des sous-requêtes présentes dans les colonnes.
SELECT z.*
FROM ORASSADM.ZEN_ATTDIG_ASAC_SEARCH z
WHERE z.SEARCH_CODEINTE = 6005
  AND z.SEARCH_NUMEPOLI = 1010003093
  AND z.SEARCH_NUMEAVEN = 6;
