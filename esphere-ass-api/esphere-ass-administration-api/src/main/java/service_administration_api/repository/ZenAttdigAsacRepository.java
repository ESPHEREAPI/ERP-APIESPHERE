package service_administration_api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import service_administration_api.entite.ZenAttdigAsac;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@Repository
public interface ZenAttdigAsacRepository extends JpaRepository<ZenAttdigAsac, String> {

    // 🔍 Recherche simple
    //List<ZenAttdigAsac> findByNumeroPolice(String numeroPolice);
    Optional<ZenAttdigAsac> findByImmatriculation(String immatriculation);

    // 🔍 Recherche par assuré
    List<ZenAttdigAsac> findByNomAssureContainingIgnoreCase(String nom);

    List<ZenAttdigAsac> findByTelAssure(String telephone);

    // 🔍 Recherche par souscripteur
    List<ZenAttdigAsac> findByNomSouscripteurContainingIgnoreCase(String nom);

    // 🔍 Recherche véhicule
    List<ZenAttdigAsac> findByMarque(String marque);

    List<ZenAttdigAsac> findByCategorie(String categorie);

    List<ZenAttdigAsac> findByUsage(String usage);

    @Query("SELECT z FROM ZenAttdigAsac z WHERE z.numeroPolice LIKE CONCAT('%', :numeroPolice, '%')")
    List<ZenAttdigAsac> findByNumeroPolice(@Param("numeroPolice") String numeroPolice);

    // 🔍 Recherche par période (contrat)
    List<ZenAttdigAsac> findByDateEffetBetween(LocalDate debut, LocalDate fin);

    List<ZenAttdigAsac> findByDateEcheanceBefore(LocalDate date);

    List<ZenAttdigAsac> findByDateEcheanceAfter(LocalDate date);

    // 🔍 Recherche combinée
    List<ZenAttdigAsac> findByNomAssureContainingIgnoreCaseAndUsage(String nom, String usage);

    List<ZenAttdigAsac> findByMarqueAndCategorie(String marque, String categorie);

    // 🔍 Conducteur
    List<ZenAttdigAsac> findByNumeroPermis(String numeroPermis);

    // 🔍 Zone / agence
    List<ZenAttdigAsac> findByZoneCirculation(String zone);

    List<ZenAttdigAsac> findByOfficeCode(Integer officeCode);

    // 🔍 Comptage
    long countByUsage(String usage);

    long countByDateEffetBetween(LocalDate debut, LocalDate fin);

    // Remplacer cette méthode dérivée par une @Query native
    @Query(value = """
        SELECT /*+ FIRST_ROWS(1) NO_MERGE */
            'ASAC_Zenithe' AS ORGANIZATION_CODE,
                      q.codeinte AS OFFICE_CODE,
                      'Cima' AS CERTIFICATE_TYPE,
                      DECODE (q.codecate, 1050, 'moto', 'auto')
                         AS COULEUR_D_ATTESTATION_A_EDITER,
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
                        WHERE codecate = q.codecate AND codusaau = ua.codusaau)
                         AS USAGE_DU_VEHICULE,
                      (SELECT libeusa
                         FROM zen_asac_usage
                        WHERE codeusa =
                                 (SELECT codeusa
                                    FROM zen_usage_digit
                                   WHERE codecate = q.codecate AND codusaau = ua.codusaau))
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
                      nvl(a.mailres1,a.mailassu) AS ADRESSE_EMAIL_DU_SOUSCRIPTEUR,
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
                      NVL (a.regicomm, a.numepate) AS TAXPAYER_NUMBER,
                      r.poidvehi AS VEHICLE_GROSS_WEIGHT,
                      r.cylivehi,
                      NULL CHARGE_UTILE,
                      (SELECT CASE WHEN NVL(valenume, 0) > 0 THEN 1 ELSE 0 END
                         FROM risque_caract
                        WHERE     codeinte = q.codeinte
                              AND numepoli = q.numepoli
                              AND coderisq = q.coderisq
                              AND codecara = 'CRGR')
                         civil_liability,
                      (SELECT DECODE(valebool, 'O', 1, 0)
                         FROM risque_caract
                        WHERE     codeinte = q.codeinte
                              AND numepoli = q.numepoli
                              AND coderisq = q.coderisq
                              AND codecara = 'ADC')
                         vehicle_dual_control,
                      (SELECT DECODE (valecode, 4, 1, 5, 1, 2, 1, 0)
                         FROM risque_caract
                        WHERE     codeinte = q.codeinte
                              AND numepoli = q.numepoli
                              AND coderisq = q.coderisq
                              AND codecara = 'VCAT')
                         vehicle_is_utility,
                      (SELECT DECODE (valecode, 2, 0, 1)
                         FROM risque_caract
                        WHERE     codeinte = q.codeinte
                              AND numepoli = q.numepoli
                              AND coderisq = q.coderisq
                              AND codecara = 'TEC')
                         vehicle_engine_type,
                      hr.remorque,
                      hr.IMMATRICULATION_REMORQUE,
                      hr.CHASSIS_REMORQUE,
                      hr.MARQUE_REMO,
                      hr.TYPE_REMORQUE,
                      hr.ANNE_REMORQUE,
                      hr.POIDS_REMORQUE,
                      hr.CHARGE_UTILE_REMORQUE,
                      hr.REMORQUE_MATIERE_INFLAMMABLE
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
                          WHERE     datecomp BETWEEN '01/01/2024' AND SYSDATE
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
                                AVENMODI,
                                numeaven,
                                MAX (numechas) AS numechas,
                                MAX (numeimma) AS numeimma,
                                MAX (nombplac) AS nombplac,
                                MAX (typevehi) AS modele,
                                MAX (marqvehi) AS marque,
                                MAX (codgenau) AS codgenau,
                                MAX (puisvehi) AS puisvehi,
                                MAX (typemote) AS typemote,
                                MIN (codezone) AS codezone,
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
                                MAX (chasremo) CHASSIS_REMORQUE,
                                MAX (marqremo) MARQUE_REMO,
                                MAX (TYPEREMO) TYPE_REMORQUE,
                                MAX (ANNEREMO) ANNE_REMORQUE,
                                -- Temporary business rule: CHAUTIRE supplies both trailer weights.
                                MAX (CHAUTIRE) POIDS_REMORQUE,
                                MAX (CHAUTIRE) CHARGE_UTILE_REMORQUE,
                                MAX (NVL (matiinfl, 'N')) REMORQUE_MATIERE_INFLAMMABLE -- ¿ ajouté ici
                           FROM hist_risque
                       GROUP BY codeinte,
                                numepoli,
                                coderisq,
                                numeaven,
                                AVENMODI) hr
                         ON     hr.codeinte = q.codeinte
                            AND hr.numepoli = q.numepoli
                            AND hr.coderisq = q.coderisq
                            AND NVL (q.numeaven, 0) BETWEEN NVL (hr.avenmodi, 0)
                                                        AND NVL (hr.numeaven, 0) - 1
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
                          WHERE     datecomp BETWEEN '01/01/2024' AND SYSDATE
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
                            AND rc.typemouv = q.typemouv
        """, nativeQuery = true)
    List<ZenAttdigAsac> findByNumeroPoliceNative(
            @Param("numeroPolice") String numeroPolice
    );

//    @Query(value = """
//    SELECT /*+ FIRST_ROWS(1) */
//        q.codeinte                                              AS office_code,
//        'ASAC_Zenithe'                                          AS organization_code,
//        'Cima'                                                  AS certificate_type,
//        'auto'                                                  AS couleur_d_attestation_a_editer,
//        
//        hr.numechas                                             AS numero_de_chassis_du_vehicule,
//        hr.numeimma                                             AS immatriculation_du_vehicule,
//        hr.modele                                               AS modele_du_vehicule,
//        hr.modele                                               AS type_du_vehicule,
//        hr.marque                                               AS marque_du_vehicule,
//        hr.nombplac                                             AS nombre_de_place_du_vehicule,
//        hr.puisvehi                                             AS puissance_fiscale,
//        hr.codezone                                             AS zone_de_circulation,
//        hr.date_mec                                             AS date_mise_en_circulation,
//        hr.conducteur                                           AS nom_prenom_conducteur,
//        hr.datenais_cond                                        AS date_de_naissance_conducteur,
//        hr.permis                                               AS numero_permis,
//        hr.codepermis                                           AS categorie_permis,
//        hr.datdelper                                            AS date_de_delivrance_permis,
//        DECODE(hr.typemote,'E','Essence','D','Diezel','Autre')  AS energie_du_vehicule,
//        ga.libgenau                                             AS genre_du_vehicule,
//        ua.libusaau                                             AS usage_du_vehicule,
//        DECODE(q.codecate,
//            1010,'01',1020,'02',1030,'03',1040,'04',1050,'05',
//            1060,'06',1070,'07',1080,'08',1090,'09',1100,'10')  AS categorie_du_vehicule,
//        a.genrassu                                              AS type_de_souscripteur,
//        a.teleassu                                              AS numero_de_tel_du_souscripteur,
//        a.adreassu                                              AS boite_postale_du_souscripteur,
//        a.mailres1                                              AS adresse_email_du_souscripteur,
//              a.codeassu AS CODE_ASSURE,
//                             (SELECT codprofasac FROM zen_profession_digit WHERE codeprof = a.codeprof) AS PROFESSION_DE_L_ASSURE,
//                             a.codevill AS VILLE_DE_L_ASSURE,
//        a.raissoci || ' ' || a.prenassu                         AS nom_du_souscripteur,
//        a.teleassu                                              AS telephone_mobile_de_l_assure,
//        a.adreassu                                              AS boite_postale_de_l_assure,
//        a.mailres1                                              AS adresse_email_de_l_assure,
//        NVL(hr.nom_agen, a.raissoci || ' ' || a.prenassu)       AS nom_de_l_assure,
//        a.datecrea                                              AS date_de_naissance_de_l_assure,
//        a.regicomm                                              AS taxpayer_number,
//        r.poidvehi                                              AS vehicle_gross_weight,
//        q.dateeffe                                              AS date_d_effet_du_contrat,
//        q.dateeche                                              AS date_d_echeance_du_contrat,
//        q.codeinte || '-' || q.numepoli
//            || DECODE(NVL(q.numeaven,0),0,'','-'||q.numeaven)  AS numero_de_police,
//        rc.prime_rc                                             AS prime_rc,
//                     q.vignette AS DTA,
//                                        q.primnett AS prime_nette,
//                                        q.primtota AS prime_totale,
//                                        q.taxe AS tva,
//        
//        r.cylivehi                                              AS cylindree,
//        NULL                                                    AS payload_capacity,
//        DECODE((SELECT valebool FROM risque_caract WHERE codeinte = q.codeinte AND numepoli = q.numepoli AND coderisq = q.coderisq AND codecara = 'CRGR'), 'O', 1, 0) AS civil_liability,
//        DECODE((SELECT valebool FROM risque_caract WHERE codeinte = q.codeinte AND numepoli = q.numepoli AND coderisq = q.coderisq AND codecara = 'ADC'),  'O', 1, 0) AS vehicle_dual_control,
//        DECODE((SELECT valecode FROM risque_caract WHERE codeinte = q.codeinte AND numepoli = q.numepoli AND coderisq = q.coderisq AND codecara = 'VCAT'), 4, 1, 5, 1, 2, 1, 0) AS vehicle_is_utility,
//        DECODE((SELECT valecode FROM risque_caract WHERE codeinte = q.codeinte AND numepoli = q.numepoli AND coderisq = q.coderisq AND codecara = 'TEC'),  2, 0, 1) AS vehicle_engine_type,
//        (SELECT r.LIBELLE FROM ZEN_REF_PROFESSION_ASSURE r WHERE r.CODE = (SELECT codprofasac FROM zen_profession_digit WHERE codeprof = a.codeprof)) AS lib_profession_de_l_assure
//    FROM (
//        SELECT typemouv, codeinte, numepoli, codecate,
//               coderisq, codeassu, dateeffe, dateeche, numeaven, numequit
//        FROM v_ch_affaire_garantie
//        WHERE datecomp BETWEEN '01/01/2026' AND SYSDATE
//          AND codecate  BETWEEN 1010 AND 1114
//          AND codeinte  = :codeinte
//          AND numepoli  = :numepoli
//          AND ((:numeaven IS NULL AND NVL(numeaven,0) = 0)
//               OR numeaven = :numeaven)
//        GROUP BY typemouv, numequit, codeinte, numepoli,
//                 codecate, coderisq, codeassu, dateeffe, dateeche, numeaven
//    ) q
//    JOIN (
//        SELECT codeinte, numepoli, coderisq,
//               MAX(numechas) numechas, MAX(numeimma) numeimma,
//               MAX(nombplac) nombplac, MAX(typevehi) modele,
//               MAX(marqvehi) marque,  MAX(codgenau) codgenau,
//               MAX(puisvehi) puisvehi, MAX(typemote) typemote,
//               MAX(codezone) codezone, MAX(date_mec) date_mec,
//               MAX(nom_agen) nom_agen, MAX(liberisq) conducteur,
//               MAX(datenais) datenais_cond, MAX(numeperm) permis,
//               MAX(codtyppe) codepermis, MAX(datdelpe) datdelper,
//               MAX(codusaau) codusaau
//        FROM hist_risque
//        WHERE codeinte = :codeinte
//          AND numepoli = :numepoli
//        GROUP BY codeinte, numepoli, coderisq
//    ) hr ON hr.codeinte = q.codeinte
//        AND hr.numepoli = q.numepoli
//        AND hr.coderisq = q.coderisq
//    JOIN assure a ON a.codeassu = q.codeassu
//    LEFT JOIN genre_auto ga ON ga.codgenau = hr.codgenau
//    LEFT JOIN usage_auto ua ON ua.codusaau = hr.codusaau
//    LEFT JOIN risque r ON r.codeinte = q.codeinte
//        AND r.numepoli = q.numepoli
//        AND r.coderisq = q.coderisq
//    LEFT JOIN (
//        SELECT codeinte, numepoli, coderisq, numeaven, typemouv,
//               SUM(CASE WHEN codegara='A' THEN primnett ELSE 0 END) prime_rc
//        FROM v_ch_affaire_garantie
//        WHERE codeinte  = :codeinte
//          AND numepoli  = :numepoli
//          AND datecomp BETWEEN '01/01/2026' AND SYSDATE
//          AND codecate  BETWEEN 1010 AND 1114
//        GROUP BY codeinte, numepoli, coderisq, numeaven, typemouv
//    ) rc ON rc.codeinte = q.codeinte
//        AND rc.numepoli = q.numepoli
//        AND rc.coderisq = q.coderisq
//        AND NVL(rc.numeaven,0) = NVL(q.numeaven,0)
//        AND rc.typemouv = q.typemouv
//    """, nativeQuery = true)
//    List<ZenAttdigAsac> findByPoliceDecompose(
//            @Param("codeinte") Long codeinte, // ✅ NUMBER → Long
//            @Param("numepoli") Long numepoli, // ✅ NUMBER → Long
//            @Param("numeaven") Integer numeaven // ✅ NUMBER → Integer (nullable)
//    );
    @org.springframework.data.jpa.repository.QueryHints(
            @jakarta.persistence.QueryHint(name = "jakarta.persistence.query.timeout", value = "90000"))
    @Query(value = """
    SELECT /*+ FIRST_ROWS(1) */
      
'ASAC_Zenithe' AS ORGANIZATION_CODE,
                          q.codeinte AS OFFICE_CODE,
                          'Cima' AS CERTIFICATE_TYPE,
                          DECODE (q.codecate, 1050, 'moto', 'auto')
                             AS COULEUR_D_ATTESTATION_A_EDITER,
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
                            WHERE codecate = q.codecate AND codusaau = ua.codusaau)
                             AS USAGE_DU_VEHICULE,
                          (SELECT libeusa
                             FROM zen_asac_usage
                            WHERE codeusa =
                                     (SELECT codeusa
                                        FROM zen_usage_digit
                                       WHERE codecate = q.codecate AND codusaau = ua.codusaau))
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
                          nvl(NVL (a.regicomm, a.numepate),a.numpieid) AS TAXPAYER_NUMBER,
                          r.poidvehi AS VEHICLE_GROSS_WEIGHT,
                          r.cylivehi AS CYLINDREE,
                          r.poidvehi AS PAYLOAD_CAPACITY,
                          (SELECT CASE WHEN NVL(valenume, 0) > 0 THEN 1 ELSE 0 END
                             FROM risque_caract
                            WHERE     codeinte = q.codeinte
                                  AND numepoli = q.numepoli
                                  AND coderisq = q.coderisq
                                  AND codecara = 'CRGR')
                             civil_liability,
                          (SELECT DECODE(valebool, 'O', 1, 0)
                             FROM risque_caract
                            WHERE     codeinte = q.codeinte
                                  AND numepoli = q.numepoli
                                  AND coderisq = q.coderisq
                                  AND codecara = 'ADC')
                             vehicle_dual_control,
                          (SELECT DECODE (valecode, 4, 1, 5, 1, 2, 1, 0)
                             FROM risque_caract
                            WHERE     codeinte = q.codeinte
                                  AND numepoli = q.numepoli
                                  AND coderisq = q.coderisq
                                  AND codecara = 'VCAT')
                             vehicle_is_utility,
                          (SELECT DECODE (valecode, 2, 0, 1)
                             FROM risque_caract
                            WHERE     codeinte = q.codeinte
                                  AND numepoli = q.numepoli
                                  AND coderisq = q.coderisq
                                  AND codecara = 'TEC')
                             vehicle_engine_type,
                          hr.remorque,
                          hr.IMMATRICULATION_REMORQUE,
                          hr.CHASSIS_REMORQUE,
                          hr.MARQUE_REMO,
                          hr.TYPE_REMORQUE,
                          hr.ANNE_REMORQUE,
                          hr.POIDS_REMORQUE,
                          hr.CHARGE_UTILE_REMORQUE,
                          hr.REMORQUE_MATIERE_INFLAMMABLE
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
                                    AND codeinte = :codeinte
                                    AND numepoli = :numepoli
                                    AND ((:numeaven IS NULL AND NVL(numeaven, 0) = 0)
                                         OR numeaven = :numeaven)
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
                                    AVENMODI,
                                    MAX (numechas) AS numechas,
                                    MAX (numeimma) AS numeimma,
                                    MAX (nombplac) AS nombplac,
                                    MAX (typevehi) AS modele,
                                    MAX (marqvehi) AS marque,
                                    MAX (codgenau) AS codgenau,
                                    MAX (puisvehi) AS puisvehi,
                                    MAX (typemote) AS typemote,
                                    MIN (codezone) AS codezone,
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
                                    MAX (chasremo) CHASSIS_REMORQUE,
                                    MAX (marqremo) MARQUE_REMO,
                                    MAX (TYPEREMO) TYPE_REMORQUE,
                                    MAX (ANNEREMO) ANNE_REMORQUE,
                                    -- Confirmed business rule: CHAUTIRE supplies both trailer weights.
                                    MAX (CHAUTIRE) POIDS_REMORQUE,
                                    MAX (CHAUTIRE) CHARGE_UTILE_REMORQUE,
                                    MAX (NVL (matiinfl, 'N')) REMORQUE_MATIERE_INFLAMMABLE -- ¿ ajouté ici
                               FROM risque
                              WHERE codeinte = :codeinte
                                AND numepoli = :numepoli
                           GROUP BY codeinte,
                                    numepoli,
                                    coderisq,
                                    AVENMODI) hr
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
                               FROM v_ch_affaire_garantie f
                              WHERE     datecomp BETWEEN DATE '2024-01-01' AND SYSDATE
                                    AND codeinte = :codeinte
                                    AND numepoli = :numepoli
                                    AND ((:numeaven IS NULL AND NVL(numeaven, 0) = 0)
                                         OR numeaven = :numeaven)
                                    AND codecate BETWEEN 1010 AND 1114
                                    AND (sortquit = 1
                                         OR (sortquit = 0 AND f.codeinte = 1017)
                                         OR (sortquit = 0 AND (SELECT flag_imp
                                                                FROM zen_quittance
                                                               WHERE numequit = f.numequit) = 'O'))
                           GROUP BY codeinte,
                                    numepoli,
                                    coderisq,
                                    numeaven,
                                    typemouv) rc
                             ON     rc.codeinte = q.codeinte
                                AND rc.numepoli = q.numepoli
                                AND rc.coderisq = q.coderisq
                                AND NVL (rc.numeaven, 0) = NVL (q.numeaven, 0)
                                AND rc.typemouv = q.typemouv
    ORDER BY
        q.dateeffe DESC,
        q.numeaven DESC NULLS LAST
    """, nativeQuery = true)
    List<ZenAttdigAsac> findByPoliceDecompose(
            @Param("codeinte") Long codeinte,
            @Param("numepoli") Long numepoli,
            @Param("numeaven") Integer numeaven
    );
}
