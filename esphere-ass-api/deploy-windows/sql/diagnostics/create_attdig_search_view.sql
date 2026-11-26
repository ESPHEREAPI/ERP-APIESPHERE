-- PROPOSITION DBA : non exécutée par Codex.
-- Vue séparée ; ne remplace pas ZEN_ATTDIG_ASAC et ne modifie pas ses règles métier.
-- Pas de DROP, pas de synonyme public, pas de GRANT TO PUBLIC.
-- Vérifier que le nom ZEN_ATTDIG_ASAC_SEARCH est disponible avant exécution.
-- Après création, accorder SELECT uniquement au compte applicatif si nécessaire.
-- L'amélioration de performance doit être confirmée par le plan et le temps réel.

CREATE OR REPLACE VIEW ORASSADM.ZEN_ATTDIG_ASAC_SEARCH
(
   ORGANIZATION_CODE,
   OFFICE_CODE,
   CERTIFICATE_TYPE,
   COULEUR_D_ATTESTATION_A_EDITER,
   PRIME_RC,
   DTA,
   PRIME_NETTE,
   PRIME_TOTALE,
   TVA,
   CODE_EXONERATION,
   CARTE_ROSE,
   FICHIER_CENTRAL,
   ACCESSOIRES,
   ENERGIE_DU_VEHICULE,
   LIB_ENERGIE_DU_VEHICULE,
   NUMERO_DE_CHASSIS_DU_VEHICULE,
   GENRE_DU_VEHICULE,
   LIB_GENRE_DU_VEHICULE,
   CATEGORIE_DU_VEHICULE,
   TYPE_DU_VEHICULE,
   LIBE_TYPE_VEHI,
   USAGE_DU_VEHICULE,
   LIB_USAGE_DU_VEHICULE,
   MARQUE_DU_VEHICULE,
   MODELE_DU_VEHICULE,
   NOMBRE_DE_PLACE_DU_VEHICULE,
   TYPE_DE_SOUSCRIPTEUR,
   LIB_TYPE_DE_SOUSCRIPTEUR,
   NUMERO_DE_TEL_DU_SOUSCRIPTEUR,
   BOITE_POSTALE_DU_SOUSCRIPTEUR,
   ADRESSE_EMAIL_DU_SOUSCRIPTEUR,
   NOM_DU_SOUSCRIPTEUR,
   TELEPHONE_MOBILE_DE_L_ASSURE,
   BOITE_POSTALE_DE_L_ASSURE,
   ADRESSE_EMAIL_DE_L_ASSURE,
   CODE_ASSURE,
   PROFESSION_DE_L_ASSURE,
   LIB_PROFESSION_DE_L_ASSURE,
   VILLE_DE_L_ASSURE,
   NOM_DE_L_ASSURE,
   DATE_DE_NAISSANCE_DE_L_ASSURE,
   IMMATRICULATION_DU_VEHICULE,
   NUMERO_DE_POLICE,
   DATE_D_EFFET_DU_CONTRAT,
   DATE_D_ECHEANCE_DU_CONTRAT,
   DATE_MISE_EN_CIRCULATION,
   PUISSANCE_FISCALE,
   ZONE_DE_CIRCULATION,
   NOM_PRENOM_CONDUCTEUR,
   DATE_DE_NAISSANCE_CONDUCTEUR,
   NUMERO_PERMIS,
   CATEGORIE_PERMIS,
   DATE_DE_DELIVRANCE_PERMIS,
   TAXPAYER_NUMBER,
   VEHICLE_GROSS_WEIGHT,
   CYLINDREE,
   PAYLOAD_CAPACITY,
   CIVIL_LIABILITY,
   VEHICLE_DUAL_CONTROL,
   VEHICLE_IS_UTILITY,
   VEHICLE_ENGINE_TYPE,
   REMORQUE,
   IMMATRICULATION_REMORQUE,
   REMORQUE_MATIERE_INFLAMMABLE,
   SEARCH_CODEINTE,
   SEARCH_NUMEPOLI,
   SEARCH_NUMEAVEN
)
AS
   SELECT 'ASAC_Zenithe' AS ORGANIZATION_CODE,
          q.codeinte AS OFFICE_CODE,
          'Cima' AS CERTIFICATE_TYPE,
          'auto' AS COULEUR_D_ATTESTATION_A_EDITER,
          rc.prime_rc AS PRIME_RC,
          q.vignette AS DTA,
          q.primnett AS prime_nette,
          q.primtota AS prime_totale,
          q.taxe AS tva,
          (SELECT code_exo
             FROM zen_exon_digit
            WHERE flaexotg =
                     (SELECT flaexotg
                        FROM police
                       WHERE codeinte = q.codeinte AND numepoli = q.numepoli))
             AS CODE_EXONERATION,
          q.carte_rose AS carte_rose,
          q.FICHIER_CENTRAL AS FICHIER_CENTRAL,
          q.ACCESSOIRES AS ACCESSOIRES,
          DECODE (hr.typemote,
                  'E', 'SEES',
                  'D', 'SEDI',
                  'W', 'SEEL',
                  'L', 'SEEL')
             AS ENERGIE_DU_VEHICULE,
          DECODE (hr.typemote,
                  'E', 'Essence',
                  'D', 'Diesel',
                  'W', 'Électrique',
                  'L', 'Électrique')
             AS LIB_ENERGIE_DU_VEHICULE,
          hr.numechas AS NUMERO_DE_CHASSIS_DU_VEHICULE,
          (SELECT codgenre
             FROM zen_genre_digit
            WHERE codgenau = ga.codgenau)
             AS GENRE_DU_VEHICULE,
          (SELECT libgenre
             FROM zen_asac_genre
            WHERE codgenre = (SELECT codgenre
                                FROM zen_genre_digit
                               WHERE codgenau = ga.codgenau))
             AS LIB_GENRE_DU_VEHICULE,
          --decode(ga.codgenau,'CM','GV01','CC','VG01','VI','GV01','VG','GV01','BN','GV01','NT','GV02','MT','GV03','VT','GV04','TA','GV04','GE','GV04','VU','GV04','EN','GV05','CT','GV05','CA','GV06','BU','GV06','CO','GV06','PO','GV06','MB','GV06','FO','GV07','RQ','GV08','RM','GV08','SM','GV10','TR','GV12')   AS GENRE_DU_VEHICULE,
          DECODE (q.codecate,
                  1010, '01',
                  1020, '02',
                  1030, '03',
                  1040, '04',
                  1041, '04',
                  1042, '04',
                  1050, '05',
                  1060, '06',
                  1070, '07',
                  1080, '08',
                  1090, '09',
                  1100, '10',
                  1101, '11',
                  1102, '11',
                  1103, '11',
                  1104, '11',
                  1105, '11',
                  1106, '11')
             AS CATEGORIE_DU_VEHICULE,
          NVL ( (SELECT codetype
                   FROM zen_type_digit
                  WHERE codgenau = ga.codgenau),
               (SELECT codetype
                  FROM zen_type_digit
                 WHERE codusaau = ua.codusaau))
             AS TYPE_DU_VEHICULE,
          (SELECT libetype
             FROM zen_asac_typevehi
            WHERE codetype = NVL ( (SELECT codetype
                                      FROM zen_type_digit
                                     WHERE codgenau = ga.codgenau),
                                  (SELECT codetype
                                     FROM zen_type_digit
                                    WHERE codusaau = ua.codusaau)))
             AS libe_type_vehi,
          --  DECODE(ga.codgenau ,'AM','TV01','BU','TV02','CO','TV03','MB','TV04','TA','TV06','EN','TV10','CT','TV10','CR','TV10','VG','TV10','CM','TV11','VU','TV11','TR','TV11','FO','TV11','BN','TV11','CC','TV11','GE','TV11','NT','TV11',decode(ua.codusaau,'AE','TV07','PA','TV09','LV','TV12','VR','TV13','VG','TV10')) as TYPE_DU_VEHICULE,
          (SELECT codeusa
             FROM zen_usage_digit
            WHERE codusaau = ua.codusaau)
             AS USAGE_DU_VEHICULE,
          (SELECT libeusa
             FROM zen_asac_usage
            WHERE codeusa = (SELECT codeusa
                               FROM zen_usage_digit
                              WHERE codusaau = ua.codusaau))
             AS LIB_USAGE_DU_VEHICULE,
          --decode(ua.codusaau,'PA','UV01','TP','UV02','TM','UV04','TT','UV05','TV','UV05','TE','UV05','AE','UV06','LV','UV07','EP','UV09','EM','UV09','FO','UV04','VC','UV04','FF','UV07','VR','UV10','TR','UV10','PK','UV04','UT','UV04') AS USAGE_DU_VEHICULE,
          hr.marque AS MARQUE_DU_VEHICULE,
          hr.modele AS MODELE_DU_VEHICULE,
          hr.nombplac AS NOMBRE_DE_PLACE_DU_VEHICULE,
          DECODE (a.genrassu,  'PP', 'TSPP',  'PM', 'TSPM')
             AS TYPE_DE_SOUSCRIPTEUR,
          DECODE (a.genrassu,
                  'PP', 'Personne Physique',
                  'PM', 'Personne Morale')
             LIB_TYPE_DE_SOUSCRIPTEUR,
          a.teleassu AS NUMERO_DE_TEL_DU_SOUSCRIPTEUR,
          a.adreassu AS BOITE_POSTALE_DU_SOUSCRIPTEUR,
          a.mailres1 AS ADRESSE_EMAIL_DU_SOUSCRIPTEUR,
          a.raissoci || ' ' || a.prenassu AS NOM_DU_SOUSCRIPTEUR,
          a.teleassu AS TELEPHONE_MOBILE_DE_L_ASSURE,
          a.adreassu AS BOITE_POSTALE_DE_L_ASSURE,
          a.mailres1 AS ADRESSE_EMAIL_DE_L_ASSURE,
          a.codeassu AS CODE_ASSURE,
          --   a.codeprof AS PROFESSION_DE_L_ASSURE,
          (SELECT codprofasac
             FROM zen_profession_digit
            WHERE codeprof = a.codeprof)
             PROFESSION_DE_L_ASSURE,
          (SELECT libeprof
             FROM zen_asac_prof
            WHERE codeprof = (SELECT codprofasac
                                FROM zen_profession_digit
                               WHERE codeprof = a.codeprof))
             AS LIB_PROFESSION_DE_L_ASSURE,
          a.codevill AS VILLE_DE_L_ASSURE,
          NVL (hr.nom_agen, a.raissoci || ' ' || a.prenassu)
             AS NOM_DE_L_ASSURE,
          a.datecrea AS DATE_DE_NAISSANCE_DE_L_ASSURE,
          hr.numeimma AS IMMATRICULATION_DU_VEHICULE,
             q.codeinte
          || '-'
          || q.numepoli
          || DECODE (NVL (q.numeaven, 0), 0, '', '-' || q.numeaven)
             AS NUMERO_DE_POLICE,
          q.dateeffe AS DATE_D_EFFET_DU_CONTRAT,
          q.dateeche AS DATE_D_ECHEANCE_DU_CONTRAT,
          hr.date_mec AS DATE_MISE_EN_CIRCULATION,
          hr.puisvehi AS PUISSANCE_FISCALE,
          hr.codezone AS ZONE_DE_CIRCULATION,
          hr.conducteur AS NOM_PRENOM_CONDUCTEUR,
          hr.datenais_cond AS DATE_DE_NAISSANCE_CONDUCTEUR,
          hr.permis AS NUMERO_PERMIS,
          hr.codepermis AS CATEGORIE_PERMIS,
          hr.datdelper AS DATE_DE_DELIVRANCE_PERMIS,
          a.regicomm AS TAXPAYER_NUMBER,
          r.poidvehi AS VEHICLE_GROSS_WEIGHT,
          r.cylivehi,
          NULL CHARGE_UTILE,
          (SELECT valenume
             FROM risque_caract
            WHERE     codeinte = q.codeinte
                  AND numepoli = q.numepoli
                  AND coderisq = q.coderisq
                  AND codecara = 'CRGR')
             civil_liability,
          (SELECT valebool
             FROM risque_caract
            WHERE     codeinte = q.codeinte
                  AND numepoli = q.numepoli
                  AND coderisq = q.coderisq
                  AND codecara = 'ADC')
             vehicle_dual_control,
          (SELECT DECODE (valecode,  4, 'O',  5, 'O',  2, 'O',  'N')
             FROM risque_caract
            WHERE     codeinte = q.codeinte
                  AND numepoli = q.numepoli
                  AND coderisq = q.coderisq
                  AND codecara = 'VCAT')
             vehicle_is_utility,
          (SELECT DECODE (valecode,
                          2, 'AUTRE ENGINS',
                          'ENGINS PORTUAIRES ET DE MANUTENTION')
             FROM risque_caract
            WHERE     codeinte = q.codeinte
                  AND numepoli = q.numepoli
                  AND coderisq = q.coderisq
                  AND codecara = 'TEC')
             vehicle_engine_type,
          hr.remorque,
          hr.IMMATRICULATION_REMORQUE,
          hr.REMORQUE_MATIERE_INFLAMMABLE,
          q.codeinte AS SEARCH_CODEINTE,
          q.numepoli AS SEARCH_NUMEPOLI,
          q.numeaven AS SEARCH_NUMEAVEN
     FROM                                        -- ¿ Table principale agrégée
          (  SELECT typemouv,
                    codeinte,
                    numepoli,
                    codecate,
                    codecate_q,
                    coderisq,
                    codeassu,
                    dateeffe,
                    dateeche,
                    numeaven,
                    datecomp,
                    numequit,
                    SUM (taxepri2) AS carte_rose,
                    SUM (taxepri3) AS FICHIER_CENTRAL,
                    SUM (accequit) AS ACCESSOIRES,
                    SUM (taxeprim + taxeacce - taxepri2) AS taxe,
                    SUM (accequit) AS accesoire,
                    SUM (taxepri3) AS FC,
                    SUM (timbdime) AS cp,
                    SUM (primnett) AS primnett,
                    SUM (primtota) AS primtota,
                    SUM (timbgrad) AS vignette
               FROM v_ch_affaire_garantie
              WHERE     datecomp BETWEEN DATE '2024-01-01' AND SYSDATE
                    AND codecate BETWEEN 1010 AND 1114
                    AND sortquit = 1
           GROUP BY typemouv,
                    numequit,
                    codeinte,
                    numepoli,
                    codecate_q,
                    codecate,
                    coderisq,
                    codeassu,
                    dateeffe,
                    dateeche,
                    numeaven,
                    datecomp) q
          -- ¿ UN SEUL JOIN sur hist_risque — codusaau inclus ici
          JOIN
          (  SELECT codeinte,
                    numepoli,
                    coderisq,
                    MAX (numechas) AS numechas,
                    MAX (numeimma) AS numeimma,
                    MAX (nombplac) AS nombplac,
                    MAX (typevehi) AS modele,
                    MAX (marqvehi) AS marque,
                    MAX (codgenau) AS codgenau,
                    MAX (puisvehi) AS puisvehi,
                    MAX (typemote) AS typemote,
                    MAX (codezone) AS codezone,
                    MAX (date_mec) AS date_mec,
                    MAX (nom_agen) AS nom_agen,
                    MAX (liberisq) AS conducteur,
                    MAX (datenais) AS datenais_cond,
                    MAX (numeperm) AS permis,
                    MAX (codtyppe) AS codepermis,
                    MAX (datdelpe) AS datdelper,
                    MAX (codusaau) AS codusaau,
                    DECODE (MAX (codgenau),
                            'RQ', 'O',
                            'RM', 'O',
                            MAX (NVL (flagatte, 'N')))
                       AS remorque,
                    MAX (MATRREMO) IMMATRICULATION_REMORQUE,
                    MAX (NVL (matiinfl, 'N')) REMORQUE_MATIERE_INFLAMMABLE -- ¿ ajouté ici
               FROM hist_risque
           GROUP BY codeinte, numepoli, coderisq) hr
             ON     hr.codeinte = q.codeinte
                AND hr.numepoli = q.numepoli
                AND hr.coderisq = q.coderisq
          -- ¿ JOIN assure
          JOIN assure a ON a.codeassu = q.codeassu
          -- ¿ JOIN genre_auto
          LEFT JOIN genre_auto ga ON ga.codgenau = hr.codgenau
          -- ¿ JOIN usage_auto via hr.codusaau — plus de sous-requête
          LEFT JOIN usage_auto ua ON ua.codusaau = hr.codusaau
          -- ¿ JOIN risque pour poids
          LEFT JOIN risque r
             ON     r.codeinte = q.codeinte
                AND r.numepoli = q.numepoli
                AND r.coderisq = q.coderisq
          -- ¿ Primes RC et autres en un seul passage
          LEFT JOIN
          (  SELECT codeinte,
                    numepoli,
                    coderisq,
                    numeaven,
                    typemouv,
                    SUM (CASE WHEN codegara = 'A' THEN primnett ELSE 0 END)
                       AS prime_rc,
                    SUM (CASE WHEN codegara != 'A' THEN primnett ELSE 0 END)
                       AS prime_autre_risque
               FROM v_ch_affaire_garantie
              WHERE     datecomp BETWEEN DATE '2024-01-01' AND SYSDATE
                    AND codecate BETWEEN 1010 AND 1114
                    AND sortquit = 1
           GROUP BY codeinte,
                    numepoli,
                    coderisq,
                    numeaven,
                    typemouv) rc
             ON     rc.codeinte = q.codeinte
                AND rc.numepoli = q.numepoli
                AND rc.coderisq = q.coderisq
                AND NVL (rc.numeaven, 0) = NVL (q.numeaven, 0)
                AND rc.typemouv = q.typemouv;
