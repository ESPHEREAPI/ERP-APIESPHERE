import { StockMonitorService } from '../../core/services/stock-monitor.service';
import { CommonModule }   from '@angular/common';
import { Component, Input, OnInit, OnDestroy } from '@angular/core';
import { Router, NavigationEnd, RouterModule } from '@angular/router';

import { MenuItem }      from 'primeng/api';
import { AuthService }   from '../../core/auth/auth.service';
import { StockService }  from '../../core/services/stock.service';
import { ActiveModuleService, ActiveModule, MenuTreeItem } from '../../core/services/active-module.service';
import { User }          from '../../core/model/user';
import { UserSession }   from '../../core/model/user-session';
import { Subscription, interval, distinctUntilChanged, filter } from 'rxjs';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

// Modules qui utilisent TOUJOURS les menus statiques (ignorent Oracle)
const STATIC_OVERRIDE_MODULES = new Set(['ref_adp_insurance', 'adp_insurance', 'insured_management', 'agency_accounting', 'ref_A_TIRD', 'ref_auto_insurance']);

// ── Menus statiques par module (fallback quand Oracle ne retourne rien) ────────
function mkMenu(codeModu: string, label: string, ordre: number, route?: string, children: MenuTreeItem[] = []): MenuTreeItem {
  return { codeModu, menuAsso: null, label, formAppl: route ?? null, ordre, children };
}

const STATIC_MODULE_MENUS: Record<string, MenuTreeItem[]> = {
  admin: [
    mkMenu('ADM01', 'Postes de travail',                     1),
    mkMenu('ADM02', 'Profils Utilisateurs',                  2),
    mkMenu('ADM03', 'Entités de gestion',                    3),
    mkMenu('ADM04', 'Paramétrage des devises/Cours',         4),
    mkMenu('ADM05', 'Clôtures Techniques',                   5),
    mkMenu('ADM06', 'Clôtures Automatique',                  6),
    mkMenu('ADM07', 'Init. registres de production',         7),
    mkMenu('ADM08', 'Init. registres des sinistres',         8),
    mkMenu('ADM09', 'Init. Numérotation Assuré',             9),
    mkMenu('ADM10', 'Réservation Numéro Police',             10),
    mkMenu('ADM11', 'Paramétrage Zones Obligatoires',        11),
    mkMenu('ADM12', 'Structures des Menus',                  12),
    mkMenu('ADM13', 'Rôles et Droits d\'accès',             13),
    mkMenu('ADM14', 'Changement du Mot de Passe',           14),
    mkMenu('ADM15', 'Société',                               15),
  ],
  insured_management: [
    mkMenu('INS01', 'INSURED.ASSURES', 1, undefined, [
      mkMenu('INS01_01', 'INSURED.QUALITES',               1),
      mkMenu('INS01_02', 'INSURED.PROFESSIONS',            2),
      mkMenu('INS01_03', 'INSURED.ACTIVITES',              3),
      mkMenu('INS01_04', 'INSURED.STATUTS_SOCIO',         4),
      mkMenu('INS01_05', 'INSURED.REGIONS_VILLES',        5),
      mkMenu('INS01_06', 'INSURED.QUARTIERS_SECTEURS',    6),
      mkMenu('INS01_07', 'INSURED.ASSURES_ITEM',          7),
      mkMenu('INS01_08', 'INSURED.ASSURES_MAJ',           8),
      mkMenu('INS01_09', 'INSURED.ASSURES_CONSULTATION',  9),
      mkMenu('INS01_10', 'INSURED.PROSPECTS_CONSULTATION',10),
      mkMenu('INS01_11', 'INSURED.REGROUPEMENT_DOUBLES',  11),
      mkMenu('INS01_12', 'INSURED.FUSION_DOUBLES',        12),
      mkMenu('INS01_13', 'INSURED.CONVENTIONS',           13),
      mkMenu('INS01_14', 'INSURED.RECHERCHE_MULTICRITERES',14),
    ]),
  ],
  adp_insurance: (() => {
    const prod = (p: string) => [
      mkMenu(`${p}P01`,'ADPINS.AFF_NOUVELLES_NORMAL',          1),
      mkMenu(`${p}P02`,'ADPINS.AFF_NOUVELLES_FORCAGE',         2),
      mkMenu(`${p}P03`,'ADPINS.AFF_NOUVELLES_DIFFERE',         3),
      mkMenu(`${p}P04`,'ADPINS.AVENANTS_NORMAL',               4),
      mkMenu(`${p}P05`,'ADPINS.AVENANTS_FORCAGE',              5),
      mkMenu(`${p}P06`,'ADPINS.PRODUCTION_CONSULTATION',       6),
      mkMenu(`${p}P07`,'ADPINS.MODIFICATION_SMP',              7),
      mkMenu(`${p}P08`,'ADPINS.ANNULATION_ACTES',              8),
      mkMenu(`${p}P09`,'ADPINS.DEVALIDATION_ACTES',            9),
      mkMenu(`${p}P10`,'ADPINS.ORDRE_ENCAISSEMENTS',           10),
      mkMenu(`${p}P11`,'ADPINS.REDRESSEMENT_QUITTANCE',        11),
      mkMenu(`${p}P12`,'ADPINS.ENCAISSEMENTS_SAISIE',          12),
      mkMenu(`${p}P13`,'ADPINS.ENCAISSEMENTS_ANNULATION',      13),
      mkMenu(`${p}P14`,'ADPINS.ENCAISSEMENTS_CONSULTATION',    14),
      mkMenu(`${p}P15`,'ADPINS.ORD_ECHEANCES',                 15),
      mkMenu(`${p}P16`,'ADPINS.ECHEANCIER_PAIEMENT',           16),
      mkMenu(`${p}P17`,'ADPINS.ENCAISSEMENT_ECHEANCES',        17),
      mkMenu(`${p}P18`,'ADPINS.ECHEANCIER_ENCAISSEMENTS_SV',   18),
      mkMenu(`${p}P19`,'ADPINS.ECHEANCIER_ENCAISSEMENTS_C',    19),
      mkMenu(`${p}P20`,'ADPINS.SALAIRES_VERSEMENTS',           20),
    ];
    const sinStd = (p: string) => [
      mkMenu(`${p}S01`,'ADPINS.SINISTRES_SUIVI',          1),
      mkMenu(`${p}S02`,'ADPINS.SINISTRES_CONSULTATION',   2),
      mkMenu(`${p}S03`,'ADPINS.EVENEMENTS_CONSULTATION',  3),
      mkMenu(`${p}S04`,'ADPINS.INSTANCES_JUDICIAIRES',    4),
      mkMenu(`${p}S05`,'ADPINS.INSTANCES_JUDICIAIRES_C',  5),
      mkMenu(`${p}S06`,'ADPINS.REGLEMENTS_ITEM',          6),
      mkMenu(`${p}S07`,'ADPINS.ENCAISSEMENTS_RECOURS',    7),
    ];
    const sinSante = (p: string) => [
      mkMenu(`${p}S01`,'ADPINS.PRISE_CHARGE_MALADIE',      1),
      mkMenu(`${p}S02`,'ADPINS.REMBOURSEMENT_MALADIE',     2),
      mkMenu(`${p}S03`,'ADPINS.REGLEMENT_BORDEREAU_MALADIE',3),
      mkMenu(`${p}S04`,'ADPINS.FACTURE_TIERS_PAYANTS',     4),
      mkMenu(`${p}S05`,'ADPINS.REGLEMENT_FACTURE_TIERS',   5),
      mkMenu(`${p}S06`,'ADPINS.SINISTRES_SUIVI',           6),
      mkMenu(`${p}S07`,'ADPINS.SINISTRES_CONSULTATION',    7),
      mkMenu(`${p}S08`,'ADPINS.EVENEMENTS_CONSULTATION',   8),
      mkMenu(`${p}S09`,'ADPINS.INSTANCES_JUDICIAIRES',     9),
      mkMenu(`${p}S10`,'ADPINS.INSTANCES_JUDICIAIRES_C',   10),
      mkMenu(`${p}S11`,'ADPINS.REGLEMENTS_ITEM',           11),
      mkMenu(`${p}S12`,'ADPINS.ENCAISSEMENTS_RECOURS',     12),
    ];
    const hist = (p: string) => [
      mkMenu(`${p}H01`,'ADPINS.AFF_NOUVELLES_HISTORIQUE',  1),
      mkMenu(`${p}H02`,'ADPINS.AVENANTS_HISTORIQUE',       2),
      mkMenu(`${p}H03`,'ADPINS.SINISTRES_HISTORIQUE',      3),
      mkMenu(`${p}H04`,'ADPINS.REGLEMENTS_HISTORIQUE',     4),
      mkMenu(`${p}H05`,'ADPINS.ENCAISSEMENTS_HISTORIQUE',  5),
    ];
    return [
      mkMenu('ADPINS01','ADPINS.ACCIDENTS_CORPORELS', 1, undefined, [
        mkMenu('ADPINS01_PROD','ADPINS.PRODUCTION', 1, undefined, prod('AI01_')),
        mkMenu('ADPINS01_SIN', 'ADPINS.SINISTRES',  2, undefined, sinStd('AI01_')),
        mkMenu('ADPINS01_HIST','ADPINS.HISTORIQUE',  3, undefined, hist('AI01_')),
      ]),
      mkMenu('ADPINS02','ADPINS.SANTE_GROUPE', 2, undefined, [
        mkMenu('ADPINS02_PROD','ADPINS.PRODUCTION', 1, undefined, prod('AI02_')),
        mkMenu('ADPINS02_SIN', 'ADPINS.SINISTRES',  2, undefined, sinSante('AI02_')),
        mkMenu('ADPINS02_HIST','ADPINS.HISTORIQUE',  3, undefined, hist('AI02_')),
      ]),
      mkMenu('ADPINS03','ADPINS.ASSURANCE_VOYAGE', 3, undefined, [
        mkMenu('ADPINS03_PROD','ADPINS.PRODUCTION', 1, undefined, prod('AI03_')),
        mkMenu('ADPINS03_SIN', 'ADPINS.SINISTRES',  2, undefined, sinStd('AI03_')),
        mkMenu('ADPINS03_HIST','ADPINS.HISTORIQUE',  3, undefined, hist('AI03_')),
      ]),
      mkMenu('ADPINS04','ADPINS.AUTRES_ASSURANCES', 4, undefined, [
        mkMenu('ADPINS04_SIN', 'ADPINS.SINISTRES',  1, undefined, sinStd('AI04_')),
        mkMenu('ADPINS04_HIST','ADPINS.HISTORIQUE',  2, undefined, hist('AI04_')),
      ]),
      mkMenu('ADPINS05','ADPINS.REGLEMENTS', 5),
      mkMenu('ADPINS06','ADPINS.TRAITEMENT', 6, undefined, [
        mkMenu('ADPINS06_01','ADPINS.STOCK_ATTESTATION',       1),
        mkMenu('ADPINS06_02','ADPINS.AUTORISATION_REGLEMENT',  2),
        mkMenu('ADPINS06_03','ADPINS.MAJ_BAREME',              3),
        mkMenu('ADPINS06_04','ADPINS.COURS_CHANGE',            4),
        mkMenu('ADPINS06_05','ADPINS.RECHERCHE_MULTICRITERES', 5),
      ]),
      mkMenu('ADPINS07','ADPINS.EDITIONS',         7),
      mkMenu('ADPINS08','ADPINS.APPL_SPECIFIQUES', 8),
    ];
  })(),
  ref_adp_insurance: [
    mkMenu('ADP01', 'ADP.PRODUITS',         1, undefined, [
      mkMenu('ADP01_01', 'ADP.CLASSES_ASSURANCE',             1),
      mkMenu('ADP01_02', 'ADP.BRANCHES_CATEGORIES',           2),
      mkMenu('ADP01_03', 'ADP.EXCLUSIONS_GARANTIES',          3),
      mkMenu('ADP01_04', 'ADP.DEPENDANCE_GARANTIES',          4),
      mkMenu('ADP01_05', 'ADP.CONDITIONS_GARANTIE',           5),
      mkMenu('ADP01_06', 'ADP.DUREES_COUVERTURE',             6),
      mkMenu('ADP01_07', 'ADP.DUREES_POSSIBLES_GARANTIE',     7),
      mkMenu('ADP01_08', 'ADP.OPTIONS_COUVERTURE',            8),
      mkMenu('ADP01_09', 'ADP.GARANTIES_OPTION_COUVERTURE',   9),
      mkMenu('ADP01_10', 'ADP.REASSURANCE_PRODUCTION',        10),
      mkMenu('ADP01_11', 'ADP.BRANCHE_REASSURANCE',           11),
      mkMenu('ADP01_12', 'ADP.CLASSES_RISQUE',                12),
    ]),
    mkMenu('ADP02', 'ADP.PRODUCTION',       2, undefined, [
      mkMenu('ADP02_01', 'ADP.REGISTRES',                        1),
      mkMenu('ADP02_02', 'ADP.TYPES_QUITTANCES',                 2),
      mkMenu('ADP02_03', 'ADP.FRACTIONNEMENT_PRIME',             3),
      mkMenu('ADP02_04', 'ADP.FRACTIONNEMENT_PRIME_CATEGORIE',   4),
      mkMenu('ADP02_05', 'ADP.MODES_PAIEMENT',                   5),
      mkMenu('ADP02_06', 'ADP.AVENANTS',                         6),
      mkMenu('ADP02_07', 'ADP.RELANCE',                          7),
      mkMenu('ADP02_08', 'ADP.PARAMETRAGE_BENEFICIAIRES',        8),
      mkMenu('ADP02_09', 'ADP.FRAIS_GESTION',                    9),
      mkMenu('ADP02_10', 'ADP.TAXES_COMMISSIONS',                10),
      mkMenu('ADP02_11', 'ADP.REGIONS_VILLES',                   11),
      mkMenu('ADP02_12', 'ADP.COLONNES_ETAT_BORDERAUX',          12),
      mkMenu('ADP02_13', 'ADP.NATURE_DOCUMENT',                  13),
      mkMenu('ADP02_14', 'ADP.TYPE_DOCUMENT',                    14),
      mkMenu('ADP02_15', 'ADP.TYPE_DOCUMENT_CATEGORIE',          15),
      mkMenu('ADP02_16', 'ADP.GESTION_STOCK_DOCUMENT',           16),
      mkMenu('ADP02_17', 'ADP.STOCK_ATTESTATIONS',               17),
      mkMenu('ADP02_18', 'ADP.CONSULTATION_STOCK_DOCUMENT',      18),
      mkMenu('ADP02_19', 'ADP.STRUCTURE_IMPORT_RISQUES',         19),
      mkMenu('ADP02_20', 'ADP.STRUCTURE_IMPORT_MEMBRES',         20),
      mkMenu('ADP02_21', 'ADP.PARAMETRES_ETATS_PRODUCTION',      21),
    ]),
    mkMenu('ADP03', 'ADP.SINISTRES',        3, undefined, [
      mkMenu('ADP03_01', 'ADP.REGISTRES_SINISTRES',              1),
      mkMenu('ADP03_02', 'ADP.SORTS_SINISTRES',                  2),
      mkMenu('ADP03_03', 'ADP.NATURES_SINISTRES',                3),
      mkMenu('ADP03_04', 'ADP.NATURES_SINISTRES_CATEGORIE',      4),
      mkMenu('ADP03_05', 'ADP.CAUSES_SINISTRES',                 5),
      mkMenu('ADP03_06', 'ADP.CAUSES_SINISTRES_CATEGORIE',       6),
      mkMenu('ADP03_07', 'ADP.EVENEMENTS_GARANTIS',              7),
      mkMenu('ADP03_08', 'ADP.EVENEMENTS_GARANTIS_CATEGORIE',    8),
      mkMenu('ADP03_09', 'ADP.CARACTERISTIQUES_SINISTRES',       9),
      mkMenu('ADP03_10', 'ADP.MOTIFS_REJETS',                    10),
      mkMenu('ADP03_11', 'ADP.DELAI_ATTENTE',                    11),
      mkMenu('ADP03_12', 'ADP.EVENEMENTS_SUIVI',                 12),
      mkMenu('ADP03_13', 'ADP.CONTROLE_EVALUATION',              13),
      mkMenu('ADP03_14', 'ADP.PARAMETRAGE_DOUBLE_EFFET',         14),
      mkMenu('ADP03_15', 'ADP.PARAMETRAGE_DEPOT_FACTURE',        15),
      mkMenu('ADP03_16', 'ADP.REGLEMENTS',                       16),
      mkMenu('ADP03_17', 'ADP.ACTIONS',                          17),
      mkMenu('ADP03_18', 'ADP.INSTANCES_JUDICIAIRES',            18),
      mkMenu('ADP03_19', 'ADP.PARAMETRES_ETATS_SINISTRES',       19),
    ]),
    mkMenu('ADP04', 'ADP.TARIFS',           4, undefined, [
      mkMenu('ADP04_01', 'ADP.TYPES_TARIFS',                         1),
      mkMenu('ADP04_02', 'ADP.TYPES_TARIFS_CATEGORIE',               2),
      mkMenu('ADP04_03', 'ADP.UNITES_CARACTERISTIQUES',              3),
      mkMenu('ADP04_04', 'ADP.RELATIONS_CARACTERISTIQUES',           4),
      mkMenu('ADP04_05', 'ADP.RELATIONS_CARACTERISTIQUES_SINISTRE',  5),
      mkMenu('ADP04_06', 'ADP.CONDITIONS_CARACTERISTIQUES',          6),
      mkMenu('ADP04_07', 'ADP.CARACTERISTIQUES_EDITIONS',            7),
      mkMenu('ADP04_08', 'ADP.CARACTERISTIQUES_RUBRIQUES_EDITIONS',  8),
      mkMenu('ADP04_09', 'ADP.FORCAGE_PRIME_ZERO',                   9),
      mkMenu('ADP04_10', 'ADP.REDUCTION_COMMERCIALE',                10),
      mkMenu('ADP04_11', 'ADP.REDUCTION_GROUPE',                     11),
      mkMenu('ADP04_12', 'ADP.PRESTATIONS',                          12),
      mkMenu('ADP04_13', 'ADP.PRESTATIONS_RUBRIQUES',                13),
      mkMenu('ADP04_14', 'ADP.BAREME_MALADIE',                       14),
      mkMenu('ADP04_15', 'ADP.MODELES_PRESTATIONS',                  15),
      mkMenu('ADP04_16', 'ADP.NATURES_OPERATIONS',                   16),
      mkMenu('ADP04_17', 'ADP.NATURES_MALADIES',                     17),
      mkMenu('ADP04_18', 'ADP.PARAMETRAGES_MEDICAMENTS',             18),
      mkMenu('ADP04_19', 'ADP.MODELE_EXCLUSION_MALADIE',             19),
      mkMenu('ADP04_20', 'ADP.ASSISTANCE_VOYAGE',                    20),
      mkMenu('ADP04_21', 'ADP.TARIF_TABLEAU',                        21),
      mkMenu('ADP04_22', 'ADP.TABLES_COMMUTATION',                   22),
      mkMenu('ADP04_23', 'ADP.CHARGEMENT_TABLES_COMMUTATION',        23),
      mkMenu('ADP04_24', 'ADP.TARIF_LECTURE_DIRECTE',                24),
      mkMenu('ADP04_25', 'ADP.TARIF_PRODUCTION',                     25),
      mkMenu('ADP04_26', 'ADP.METHODE_CALCUL_SINISTRE',              26),
    ]),
    mkMenu('ADP05', 'ADP.ENTITES_EXTERNES', 5, undefined, [
      mkMenu('ADP05_01', 'ADP.TYPES_INTERMEDIAIRES',    1),
      mkMenu('ADP05_02', 'ADP.INTERMEDIAIRES',          2),
      mkMenu('ADP05_03', 'ADP.TYPES_APPORTEURS',        3),
      mkMenu('ADP05_04', 'ADP.APPORTEURS',              4),
      mkMenu('ADP05_05', 'ADP.NATURES_AUXILIAIRES',     5),
      mkMenu('ADP05_06', 'ADP.AUXILIAIRES_BENEFICIAIRES',6),
      mkMenu('ADP05_07', 'ADP.BANQUES',                 7),
      mkMenu('ADP05_08', 'ADP.CAISSES',                 8),
    ]),
  ],
  agency_accounting: [
    mkMenu('CA01', 'CPTA.REFERENTIEL', 1, undefined, [
      mkMenu('CA01_01', 'CPTA.COMPTES_AGENCES',          1),
      mkMenu('CA01_02', 'CPTA.EMETTEURS_BENEFICIAIRES',  2),
      mkMenu('CA01_03', 'CPTA.BANQUES',                  3),
      mkMenu('CA01_04', 'CPTA.CAISSES',                  4),
      mkMenu('CA01_05', 'CPTA.MODES_PAIEMENT',           5),
      mkMenu('CA01_06', 'CPTA.RUBRIQUES_BUDGET',         6),
      mkMenu('CA01_07', 'CPTA.TYPE_MVT_FC',              7),
      mkMenu('CA01_08', 'CPTA.TAUX_RETENUE',             8),
    ]),
    mkMenu('CA02', 'CPTA.COMPTA_AGENCE', 2, undefined, [
      mkMenu('CA02_01', 'CPTA.GENERER_FEUILLE_CAISSE',       1),
      mkMenu('CA02_02', 'CPTA.FEUILLE_CAISSE_AGENCE',        2),
      mkMenu('CA02_03', 'CPTA.ENCAISSEMENT_FEUILLE_SIEGE',   3),
      mkMenu('CA02_04', 'CPTA.BORDEREAUX_COMMISSIONS',       4),
      mkMenu('CA02_05', 'CPTA.BORD_COMMISSIONS_APPORTEUR',   5),
      mkMenu('CA02_06', 'CPTA.BORD_COMMISSIONS_COLLECTEUR',  6),
      mkMenu('CA02_07', 'CPTA.REGLEMENT_COMM_APPORTEUR',     7),
      mkMenu('CA02_08', 'CPTA.BORDEREAUX_COASSURANCES',      8),
      mkMenu('CA02_09', 'CPTA.REGLEMENT_FEUILLE_SIEGE',      9),
      mkMenu('CA02_10', 'CPTA.RAPPROCHEMENT_SINISTRES',      10),
      mkMenu('CA02_11', 'CPTA.RAPPROCHEMENT_RECOURS',        11),
      mkMenu('CA02_12', 'CPTA.BORDEREAUX_RISTOURNES',        12),
    ]),
    mkMenu('CA03', 'CPTA.DEPENSES_RECETTES', 3, undefined, [
      mkMenu('CA03_01', 'CPTA.CAISSE_SAISIE_RECU',           1),
      mkMenu('CA03_02', 'CPTA.LETTRAGE_RECUS',               2),
      mkMenu('CA03_03', 'CPTA.RECETTES_SAISIE',              3),
      mkMenu('CA03_04', 'CPTA.RECETTES_VALIDATION',          4),
      mkMenu('CA03_05', 'CPTA.RECETTES_ANNULATION',          5),
      mkMenu('CA03_06', 'CPTA.RECETTES_CONSULTATION',        6),
      mkMenu('CA03_07', 'CPTA.LISTE_RECETTES_PERIODE',       7),
      mkMenu('CA03_08', 'CPTA.TOUTES_RECETTES_LISTE',        8),
      mkMenu('CA03_09', 'CPTA.LISTE_RECUS_TECH_PERIODE',     9),
      mkMenu('CA03_10', 'CPTA.FICHE_DEPENSE_ORDRE',          10),
      mkMenu('CA03_11', 'CPTA.FICHE_DEPENSE_SAISIE',         11),
      mkMenu('CA03_12', 'CPTA.FICHE_DEPENSE_VALIDATION',     12),
      mkMenu('CA03_13', 'CPTA.FICHE_DEPENSE_ANNULATION',     13),
      mkMenu('CA03_14', 'CPTA.FICHE_DEPENSE_CONSULTATION',   14),
      mkMenu('CA03_15', 'CPTA.LISTE_DEPENSES_PERIODE',       15),
      mkMenu('CA03_16', 'CPTA.TOUTES_DEPENSES_LISTE',        16),
      mkMenu('CA03_17', 'CPTA.BORDEREAUX_VERSEMENTS',        17),
      mkMenu('CA03_18', 'CPTA.VIREMENTS',                    18),
      mkMenu('CA03_19', 'CPTA.SITUATION_PROVISIONS',         19),
      mkMenu('CA03_20', 'CPTA.SITUATION_SOLDES_TRESORERIE',  20),
      mkMenu('CA03_21', 'CPTA.SITUATION_CAISSE',             21),
      mkMenu('CA03_22', 'CPTA.CLOTURE_JOURNEE',              22),
    ]),
    mkMenu('CA04', 'CPTA.REGLEMENTS', 4, undefined, [
      mkMenu('CA04_01', 'CPTA.BORD_REGL_SINISTRE_INSTANCE',  1),
      mkMenu('CA04_02', 'CPTA.BORD_RECOURS_INSTANCE',        2),
      mkMenu('CA04_03', 'CPTA.REGL_SINISTRE_VALIDATION_LOT', 3),
      mkMenu('CA04_04', 'CPTA.IMPRESSION_LETTRES_CHEQUE',    4),
      mkMenu('CA04_05', 'CPTA.REGLEMENTS_SINI_VALIDES',      5),
      mkMenu('CA04_06', 'CPTA.RECOURS_VALIDES',              6),
      mkMenu('CA04_07', 'CPTA.LISTE_REGLEMENTS_SINISTRES',   7),
      mkMenu('CA04_08', 'CPTA.AVANCES_ANNULATION',           8),
      mkMenu('CA04_09', 'CPTA.AVANCES_CONSULTATION',         9),
    ]),
    mkMenu('CA05', 'CPTA.CONSULTATIONS', 5, undefined, [
      mkMenu('CA05_01', 'CPTA.CONSULT_BRANCHE_AUTO', 1, undefined, [
        mkMenu('CA05_01_01', 'CPTA.PRODUCTION_CONSULTATION',          1),
        mkMenu('CA05_01_02', 'CPTA.PRODUCTION_FLOTTE_CONSULTATION',   2),
        mkMenu('CA05_01_03', 'CPTA.VEHICULES_CONSULTATION',           3),
        mkMenu('CA05_01_04', 'CPTA.ENCAISSEMENTS_CONSULTATION',       4),
        mkMenu('CA05_01_05', 'CPTA.ECHEANCIER_ENCAISSEMENTS_CONSULT', 5),
        mkMenu('CA05_01_06', 'CPTA.SINISTRES_CONSULTATION',           6),
        mkMenu('CA05_01_07', 'CPTA.TIERS_CONSULTATION',               7),
        mkMenu('CA05_01_08', 'CPTA.REGLEMENTS_CONSULTATION',          8),
        mkMenu('CA05_01_09', 'CPTA.ENCAISSEMENTS_RECOURS_CONSULT',    9),
        mkMenu('CA05_01_10', 'CPTA.BORDEREAU_HONORAIRES',             10),
        mkMenu('CA05_01_11', 'CPTA.LISTE_REGL_VALIDES_CONSULT',       11),
        mkMenu('CA05_01_12', 'CPTA.LISTE_ENCAISS_VALIDES_CONSULT',    12),
      ]),
      mkMenu('CA05_02', 'CPTA.CONSULT_BRANCHES_IRDT', 2),
      mkMenu('CA05_03', 'CPTA.CONSULT_BRANCHES_ADP',  3),
    ]),
    mkMenu('CA06', 'CPTA.EDITIONS_AGENCE', 6, undefined, [
      mkMenu('CA06_01', 'CPTA.SITUATION_COMPTE_INTERMEDIAIRE', 1),
      mkMenu('CA06_02', 'CPTA.COMMISSIONS_PAYEES',             2),
      mkMenu('CA06_03', 'CPTA.COMMISSIONS_A_PAYER',            3),
      mkMenu('CA06_04', 'CPTA.COMMISSIONS_PAYEES_BRANCHE',     4),
      mkMenu('CA06_05', 'CPTA.COMMISSIONS_A_PAYER_BRANCHE',    5),
      mkMenu('CA06_06', 'CPTA.SITUATION_ARRIERES',             6),
      mkMenu('CA06_07', 'CPTA.DETAIL_ARRIERES_BRANCHE',        7),
    ]),
    mkMenu('CA07', 'CPTA.EDITIONS_DEP_REC', 7, undefined, [
      mkMenu('CA07_01', 'CPTA.EDITION_RECETTES',          1),
      mkMenu('CA07_02', 'CPTA.EDITION_DEPENSES',          2),
      mkMenu('CA07_03', 'CPTA.EDITION_REQUETES_EXCEL',    3),
      mkMenu('CA07_04', 'CPTA.ETAT_VIREMENTS_PERIODIQUE', 4),
      mkMenu('CA07_05', 'CPTA.CERTIFICAT_RETENUE',        5),
      mkMenu('CA07_06', 'CPTA.DECLARATION_RETENUE',       6),
      mkMenu('CA07_07', 'CPTA.ETAT_SITUATION_FINANCIERE', 7),
    ]),
  ],
  ref_auto_insurance: [
    mkMenu('RA01', 'RAUTO.PRODUITS', 1, undefined, [
      mkMenu('RA01_01', 'RAUTO.CLASSES_ASSURANCE',            1),
      mkMenu('RA01_02', 'RAUTO.BRANCHES_CATEGORIES',          2),
      mkMenu('RA01_03', 'RAUTO.EXCLUSIONS_GARANTIES',         3),
      mkMenu('RA01_04', 'RAUTO.DEPENDANCE_GARANTIES',         4),
      mkMenu('RA01_05', 'RAUTO.CONDITIONS_GARANTIE',          5),
      mkMenu('RA01_06', 'RAUTO.DUREES_COUVERTURE',            6),
      mkMenu('RA01_07', 'RAUTO.DUREES_MINIMALES_GARANTIES',   7),
      mkMenu('RA01_08', 'RAUTO.DUREES_POSSIBLES_GARANTIE',    8),
      mkMenu('RA01_09', 'RAUTO.DUREES_POSSIBLES_GENRE_USAGE', 9),
      mkMenu('RA01_10', 'RAUTO.OPTIONS_COUVERTURE',           10),
      mkMenu('RA01_11', 'RAUTO.GARANTIES_OPTION_COUVERTURE',  11),
      mkMenu('RA01_12', 'RAUTO.REASSURANCE_PRODUCTION',       12),
      mkMenu('RA01_13', 'RAUTO.BRANCHE_REASSURANCE',          13),
      mkMenu('RA01_14', 'RAUTO.CLASSES_RISQUE',               14),
    ]),
    mkMenu('RA02', 'RAUTO.PRODUCTION', 2, undefined, [
      mkMenu('RA02_01', 'RAUTO.REGISTRES',                  1),
      mkMenu('RA02_02', 'RAUTO.TYPES_QUITTANCES',           2),
      mkMenu('RA02_03', 'RAUTO.FRACTIONNEMENT_PRIME',       3),
      mkMenu('RA02_04', 'RAUTO.FRACTIONNEMENT_PRIME_CAT',   4),
      mkMenu('RA02_05', 'RAUTO.MODES_PAIEMENT',             5),
      mkMenu('RA02_06', 'RAUTO.AVENANTS', 6, undefined, [
        mkMenu('RA02_06_01', 'RAUTO.TYPES_AVENANTS',              1),
        mkMenu('RA02_06_02', 'RAUTO.AGENCEMENT_ACTES',            2),
        mkMenu('RA02_06_03', 'RAUTO.REGLES_ACCES',                3),
        mkMenu('RA02_06_04', 'RAUTO.RISTOURNES_AVENANTS',         4),
        mkMenu('RA02_06_05', 'RAUTO.FORCAGE_PRIME_ZERO',          5),
        mkMenu('RA02_06_06', 'RAUTO.MOTIFS_AVENANTS',             6),
        mkMenu('RA02_06_07', 'RAUTO.MOTIFS_AVENANTS_CATEGORIE',   7),
        mkMenu('RA02_06_08', 'RAUTO.MOTIFS_ANNULATION_DEVAL',     8),
      ]),
      mkMenu('RA02_07', 'RAUTO.FRAIS_GESTION',              7),
      mkMenu('RA02_08', 'RAUTO.ACC_TAXES_COMMISSIONS', 8, undefined, [
        mkMenu('RA02_08_01', 'RAUTO.TC_ACCESSOIRES',                   1),
        mkMenu('RA02_08_02', 'RAUTO.TC_TYPES_TAXES',                   2),
        mkMenu('RA02_08_03', 'RAUTO.TC_REGIMES_TAXES',                 3),
        mkMenu('RA02_08_04', 'RAUTO.TC_TAXES_PRIMES',                  4),
        mkMenu('RA02_08_05', 'RAUTO.TC_TAXES_ACCESSOIRES',             5),
        mkMenu('RA02_08_06', 'RAUTO.TC_TIMBRES_DIMENSION_COUT',        6),
        mkMenu('RA02_08_07', 'RAUTO.TC_TIMBRES_GRADUES',               7),
        mkMenu('RA02_08_08', 'RAUTO.TC_TIMBRES_GRADUES_EXCEPTIONS',    8),
        mkMenu('RA02_08_09', 'RAUTO.TC_EXONERATIONS_TIMBRES',          9),
        mkMenu('RA02_08_10', 'RAUTO.TC_COMMISSIONS_PRIMES',            10),
        mkMenu('RA02_08_11', 'RAUTO.TC_COMMISSIONS_ACCESSOIRES',       11),
        mkMenu('RA02_08_12', 'RAUTO.TC_TAXES_COMMISSIONS',             12),
        mkMenu('RA02_08_13', 'RAUTO.TC_COMMISSIONS_APPORT_PRIMES',     13),
        mkMenu('RA02_08_14', 'RAUTO.TC_COMMISSIONS_APPORT_ACCESS',     14),
        mkMenu('RA02_08_15', 'RAUTO.TC_TAXES_COMMISSIONS_APPORT',      15),
        mkMenu('RA02_08_16', 'RAUTO.TC_COMMISSIONS_ENCAISSEMENTS',     16),
        mkMenu('RA02_08_17', 'RAUTO.TC_MODE_ENCAISS_TAXES',            17),
      ]),
      mkMenu('RA02_09', 'RAUTO.ZONES',                       9),
      mkMenu('RA02_10', 'RAUTO.REGIONS_VILLES',              10),
      mkMenu('RA02_11', 'RAUTO.REFERENCIEL_VEHICULES',       11),
      mkMenu('RA02_12', 'RAUTO.REFERENTIEL_VEH_MATRICULE',   12),
      mkMenu('RA02_13', 'RAUTO.GENRES_AUTOMOBILE',           13),
      mkMenu('RA02_14', 'RAUTO.USAGES_AUTOMOBILE',           14),
      mkMenu('RA02_15', 'RAUTO.SOUS_USAGE_TPV',              15),
      mkMenu('RA02_16', 'RAUTO.PERMIS_CONDUIRE',             16),
      mkMenu('RA02_17', 'RAUTO.NATURE_DOCUMENT',             17),
      mkMenu('RA02_18', 'RAUTO.TYPE_DOCUMENT',               18),
      mkMenu('RA02_19', 'RAUTO.TYPE_DOCUMENT_CATEGORIE',     19),
      mkMenu('RA02_20', 'RAUTO.STOCK_DOCUMENTS',             20),
      mkMenu('RA02_21', 'RAUTO.CONSULTATION_STOCK_DOCUMENT', 21),
      mkMenu('RA02_22', 'RAUTO.GESTION_STOCK_DOCUMENT',      22),
      mkMenu('RA02_23', 'RAUTO.PARAMETRES_ETATS_PRODUCTION', 23),
      mkMenu('RA02_24', 'RAUTO.COLONNES_ETAT_BORDERAUX',     24),
      mkMenu('RA02_25', 'RAUTO.STRUCTURE_IMPORT_RISQUES',    25),
    ]),
    mkMenu('RA03', 'RAUTO.SINISTRES', 3, undefined, [
      mkMenu('RA03_01', 'RAUTO.REGISTRES_SINISTRES',              1),
      mkMenu('RA03_02', 'RAUTO.SORTS_SINISTRES',                  2),
      mkMenu('RA03_03', 'RAUTO.TYPES_LIEUX_SINISTRES',            3),
      mkMenu('RA03_04', 'RAUTO.TYPES_TIERS',                      4),
      mkMenu('RA03_05', 'RAUTO.TYPES_TIERS_CATEGORIE',            5),
      mkMenu('RA03_06', 'RAUTO.NATURES_SINISTRES',                6),
      mkMenu('RA03_07', 'RAUTO.NATURES_SINISTRES_CATEGORIE',      7),
      mkMenu('RA03_08', 'RAUTO.CAUSES_SINISTRES',                 8),
      mkMenu('RA03_09', 'RAUTO.CAUSES_SINISTRES_CATEGORIE',       9),
      mkMenu('RA03_10', 'RAUTO.EVENEMENTS_GARANTIS',              10),
      mkMenu('RA03_11', 'RAUTO.EVENEMENTS_GARANTIS_CATEGORIE',    11),
      mkMenu('RA03_12', 'RAUTO.PROVISIONS_MOYENNES_SINISTRES',    12),
      mkMenu('RA03_13', 'RAUTO.MOTIFS_DEPLACEMENT',               13),
      mkMenu('RA03_14', 'RAUTO.AUTORITES_PV',                     14),
      mkMenu('RA03_15', 'RAUTO.EVENEMENTS_SUIVI',                 15),
      mkMenu('RA03_16', 'RAUTO.REGLEMENTS', 16, undefined, [
        mkMenu('RA03_16_01', 'RAUTO.REGL_MODES_PAIEMENT',   1),
        mkMenu('RA03_16_02', 'RAUTO.TYPES_REGLEMENTS',      2),
        mkMenu('RA03_16_03', 'RAUTO.RUBRIQUES_REGLEMENTS',  3),
        mkMenu('RA03_16_04', 'RAUTO.POUVOIR_REGLEMENT',     4),
        mkMenu('RA03_16_05', 'RAUTO.CONVENTION_SINISTRE',   5),
        mkMenu('RA03_16_06', 'RAUTO.MOTIFS_ANNULATION',     6),
      ]),
      mkMenu('RA03_17', 'RAUTO.INSTANCES_JUDICIAIRES',            17),
      mkMenu('RA03_18', 'RAUTO.PARAMETRES_ETATS_SINISTRES',       18),
    ]),
    mkMenu('RA04', 'RAUTO.TARIFS', 4, undefined, [
      mkMenu('RA04_01', 'RAUTO.TYPE_TARIF_AUTOMOBILE',              1),
      mkMenu('RA04_02', 'RAUTO.TYPES_TARIFS_CATEGORIE',             2),
      mkMenu('RA04_03', 'RAUTO.UNITES_CARACTERISTIQUES',            3),
      mkMenu('RA04_04', 'RAUTO.RELATIONS_CARACT_PRODUCTION',        4),
      mkMenu('RA04_05', 'RAUTO.RELATIONS_CARACT_SINISTRES',         5),
      mkMenu('RA04_06', 'RAUTO.CONDITIONS_CARACTERISTIQUES',        6),
      mkMenu('RA04_07', 'RAUTO.BONUS_MALUS',                        7),
      mkMenu('RA04_08', 'RAUTO.REDUCTION_AUTOMOBILE',               8),
      mkMenu('RA04_09', 'RAUTO.REDUCTION_FLOTTE_AUTOMOBILE',        9),
      mkMenu('RA04_10', 'RAUTO.TARIF_TABLEAU',                      10),
      mkMenu('RA04_11', 'RAUTO.TARIF_PRODUCTION',                   11),
      mkMenu('RA04_12', 'RAUTO.METHODES_CALCUL_SINISTRES',          12),
      mkMenu('RA04_13', 'RAUTO.FORMULES_PT',                        13),
      mkMenu('RA04_14', 'RAUTO.TARIF_AUTO_TABLEAU',                 14),
    ]),
    mkMenu('RA05', 'RAUTO.ENTITES_EXTERNES', 5, undefined, [
      mkMenu('RA05_01', 'RAUTO.TYPES_INTERMEDIAIRES',       1),
      mkMenu('RA05_02', 'RAUTO.INTERMEDIAIRES',             2),
      mkMenu('RA05_03', 'RAUTO.TYPES_APPORTEURS',           3),
      mkMenu('RA05_04', 'RAUTO.APPORTEURS',                 4),
      mkMenu('RA05_05', 'RAUTO.NATURES_AUXILIAIRES',        5),
      mkMenu('RA05_06', 'RAUTO.AUXILIAIRES_BENEFICIAIRES',  6),
      mkMenu('RA05_07', 'RAUTO.BANQUES',                    7),
      mkMenu('RA05_08', 'RAUTO.CAISSES',                    8),
    ]),
  ],
  ref_A_TIRD: [
    mkMenu('RT01', 'RTIRD.PRODUITS', 1, undefined, [
      mkMenu('RT01_01', 'RTIRD.CLASSES_ASSURANCE',           1),
      mkMenu('RT01_02', 'RTIRD.BRANCHES_CATEGORIES',         2),
      mkMenu('RT01_03', 'RTIRD.EXCLUSIONS_GARANTIES',        3),
      mkMenu('RT01_04', 'RTIRD.DEPENDANCE_GARANTIES',        4),
      mkMenu('RT01_05', 'RTIRD.CONDITIONS_GARANTIE',         5),
      mkMenu('RT01_06', 'RTIRD.DUREES_COUVERTURE',           6),
      mkMenu('RT01_07', 'RTIRD.GARANTIES_MINIMALES',         7),
      mkMenu('RT01_08', 'RTIRD.DUREES_POSSIBLES_GARANTIE',   8),
      mkMenu('RT01_09', 'RTIRD.OPTIONS_COUVERTURE',          9),
      mkMenu('RT01_10', 'RTIRD.GARANTIES_OPTION_COUVERTURE', 10),
      mkMenu('RT01_11', 'RTIRD.REASSURANCE_PRODUCTION',      11),
      mkMenu('RT01_12', 'RTIRD.BRANCHE_REASSURANCE',         12),
      mkMenu('RT01_13', 'RTIRD.CLASSES_RISQUE',              13),
    ]),
    mkMenu('RT02', 'RTIRD.PRODUCTION', 2, undefined, [
      mkMenu('RT02_01', 'RTIRD.REGISTRES',                    1),
      mkMenu('RT02_02', 'RTIRD.TYPES_QUITTANCES',             2),
      mkMenu('RT02_03', 'RTIRD.FRACTIONNEMENT_PRIME',         3),
      mkMenu('RT02_04', 'RTIRD.FRACTIONNEMENT_PRIME_CAT',     4),
      mkMenu('RT02_05', 'RTIRD.MODES_PAIEMENT',               5),
      mkMenu('RT02_06', 'RTIRD.AVENANTS', 6, undefined, [
        mkMenu('RT02_06_01', 'RTIRD.TYPES_AVENANTS',            1),
        mkMenu('RT02_06_02', 'RTIRD.AGENCEMENT_ACTES',          2),
        mkMenu('RT02_06_03', 'RTIRD.REGLES_ACCES',              3),
        mkMenu('RT02_06_04', 'RTIRD.RISTOURNES_RESILIATION',    4),
        mkMenu('RT02_06_05', 'RTIRD.FORCAGE_PRIME_ZERO',        5),
        mkMenu('RT02_06_06', 'RTIRD.MOTIFS_AVENANTS',           6),
        mkMenu('RT02_06_07', 'RTIRD.MOTIFS_AVENANTS_CATEGORIE', 7),
        mkMenu('RT02_06_08', 'RTIRD.MOTIFS_ANNULATION_DEVAL',   8),
      ]),
      mkMenu('RT02_07', 'RTIRD.FRAIS_GESTION',                7),
      mkMenu('RT02_08', 'RTIRD.TAXES_COMMISSIONS', 8, undefined, [
        mkMenu('RT02_08_01', 'RTIRD.TC_ACCESSOIRES',                   1),
        mkMenu('RT02_08_02', 'RTIRD.TC_TYPES_TAXES',                   2),
        mkMenu('RT02_08_03', 'RTIRD.TC_REGIMES_TAXES',                 3),
        mkMenu('RT02_08_04', 'RTIRD.TC_TAXES_PRIMES',                  4),
        mkMenu('RT02_08_05', 'RTIRD.TC_TAXES_ACCESSOIRES',             5),
        mkMenu('RT02_08_06', 'RTIRD.TC_TAXES_COMMISSIONS',             6),
        mkMenu('RT02_08_07', 'RTIRD.TC_TIMBRES_DIMENSION',             7),
        mkMenu('RT02_08_08', 'RTIRD.TC_TIMBRES_GRADUES',               8),
        mkMenu('RT02_08_09', 'RTIRD.TC_EXONERATIONS_TIMBRES',          9),
        mkMenu('RT02_08_10', 'RTIRD.TC_COMMISSIONS_PRIMES',            10),
        mkMenu('RT02_08_11', 'RTIRD.TC_COMMISSIONS_ACCESSOIRES',       11),
        mkMenu('RT02_08_12', 'RTIRD.TC_COMMISSIONS_APPORT_PRIMES',     12),
        mkMenu('RT02_08_13', 'RTIRD.TC_COMMISSIONS_APPORT_ACCESS',     13),
        mkMenu('RT02_08_14', 'RTIRD.TC_COMMISSIONS_ENCAISSEMENTS',     14),
        mkMenu('RT02_08_15', 'RTIRD.TC_MODE_ENCAISS_TAXES',            15),
      ]),
      mkMenu('RT02_09', 'RTIRD.REGIONS_VILLES',               9),
      mkMenu('RT02_10', 'RTIRD.COLONNES_ETAT_BORDERAUX',      10),
      mkMenu('RT02_11', 'RTIRD.NATURE_DOCUMENT',              11),
      mkMenu('RT02_12', 'RTIRD.TYPE_DOCUMENT',                12),
      mkMenu('RT02_13', 'RTIRD.TYPE_DOCUMENT_CATEGORIE',      13),
      mkMenu('RT02_14', 'RTIRD.GESTION_STOCK_DOCUMENT',       14),
      mkMenu('RT02_15', 'RTIRD.STOCK_ATTESTATIONS',           15),
      mkMenu('RT02_16', 'RTIRD.CONSULTATION_STOCK_DOCUMENT',  16),
      mkMenu('RT02_17', 'RTIRD.STRUCTURE_IMPORT_RISQUES',     17),
      mkMenu('RT02_18', 'RTIRD.POUVOIR_SOUSCRIPTION',         18),
      mkMenu('RT02_19', 'RTIRD.PARAMETRES_ETATS_PRODUCTION',  19),
    ]),
    mkMenu('RT03', 'RTIRD.SINISTRES', 3, undefined, [
      mkMenu('RT03_01', 'RTIRD.REGISTRES_SINISTRES',              1),
      mkMenu('RT03_02', 'RTIRD.SORTS_SINISTRES',                  2),
      mkMenu('RT03_03', 'RTIRD.TYPES_LIEUX_SINISTRES',            3),
      mkMenu('RT03_04', 'RTIRD.TYPES_TIERS',                      4),
      mkMenu('RT03_05', 'RTIRD.TYPES_TIERS_CATEGORIE',            5),
      mkMenu('RT03_06', 'RTIRD.NATURES_SINISTRES',                6),
      mkMenu('RT03_07', 'RTIRD.NATURES_SINISTRES_CATEGORIE',      7),
      mkMenu('RT03_08', 'RTIRD.CAUSES_SINISTRES',                 8),
      mkMenu('RT03_09', 'RTIRD.CAUSES_SINISTRES_CATEGORIE',       9),
      mkMenu('RT03_10', 'RTIRD.EVENEMENTS_GARANTIS',              10),
      mkMenu('RT03_11', 'RTIRD.EVENEMENTS_GARANTIS_CATEGORIE',    11),
      mkMenu('RT03_12', 'RTIRD.PROVISIONS_MOYENNES_SINISTRES',    12),
      mkMenu('RT03_13', 'RTIRD.CARACTERISTIQUES_SINISTRES',       13),
      mkMenu('RT03_14', 'RTIRD.CARACT_SINISTRES_CAUSES',          14),
      mkMenu('RT03_15', 'RTIRD.MOTIFS_DEPLACEMENT',               15),
      mkMenu('RT03_16', 'RTIRD.EVENEMENTS_SUIVI',                 16),
      mkMenu('RT03_17', 'RTIRD.REGLEMENTS',                       17),
      mkMenu('RT03_18', 'RTIRD.INSTANCES_JUDICIAIRES',            18),
      mkMenu('RT03_19', 'RTIRD.PARAMETRES_ETATS_SINISTRES',       19),
    ]),
    mkMenu('RT04', 'RTIRD.TARIFS', 4, undefined, [
      mkMenu('RT04_01', 'RTIRD.TYPES_TARIFS',                       1),
      mkMenu('RT04_02', 'RTIRD.TYPES_TARIFS_CATEGORIE',             2),
      mkMenu('RT04_03', 'RTIRD.UNITES_CARACTERISTIQUES',            3),
      mkMenu('RT04_04', 'RTIRD.RELATIONS_CARACTERISTIQUES',         4),
      mkMenu('RT04_05', 'RTIRD.RELATIONS_CARACT_SINISTRE',          5),
      mkMenu('RT04_06', 'RTIRD.CONDITIONS_CARACTERISTIQUES',        6),
      mkMenu('RT04_07', 'RTIRD.REDUCTIONS',                         7),
      mkMenu('RT04_08', 'RTIRD.REDUCTION_FLOTTE',                   8),
      mkMenu('RT04_09', 'RTIRD.CARACTERISTIQUES_EDITIONS',          9),
      mkMenu('RT04_10', 'RTIRD.CARACTERISTIQUES_RUBRIQUES_EDITIONS',10),
      mkMenu('RT04_11', 'RTIRD.TARIF_TABLEAU',                      11),
      mkMenu('RT04_12', 'RTIRD.TARIF_PRODUCTION',                   12),
      mkMenu('RT04_13', 'RTIRD.METHODE_CALCUL_SINISTRE',            13),
    ]),
    mkMenu('RT05', 'RTIRD.ENTITES_EXTERNES', 5, undefined, [
      mkMenu('RT05_01', 'RTIRD.TYPES_INTERMEDIAIRES',       1),
      mkMenu('RT05_02', 'RTIRD.INTERMEDIAIRES',             2),
      mkMenu('RT05_03', 'RTIRD.TYPES_APPORTEURS',           3),
      mkMenu('RT05_04', 'RTIRD.APPORTEURS',                 4),
      mkMenu('RT05_05', 'RTIRD.NATURES_AUXILIAIRES',        5),
      mkMenu('RT05_06', 'RTIRD.AUXILIAIRES_BENEFICIAIRES',  6),
      mkMenu('RT05_07', 'RTIRD.BANQUES',                    7),
      mkMenu('RT05_08', 'RTIRD.CAISSES',                    8),
    ]),
  ],
  settings: [
    mkMenu('SET01', 'Paramétrage Général',  1),
    mkMenu('SET02', 'Sécurité',             2),
  ],
};

@Component({
  selector: 'app-sidebar',
  standalone: true,
  imports: [RouterModule, CommonModule, TranslatePipe],
  templateUrl: './sidebar.component.html',
  styleUrl: './sidebar.component.css'
})
export class SidebarComponent implements OnInit, OnDestroy {

  @Input() user: User | null = null;
  imagePath    = 'img/user2-160x160.jpg';
  userSession: UserSession | null = null;
  profilType:  string | null = '';

  /** Clé du menu parent actuellement ouvert (null = tous fermés) */
  expandedMenu: string | null = null;

  toggleMenu(menuKey: string): void {
    this.expandedMenu = this.expandedMenu === menuKey ? null : menuKey;
  }

  isExpanded(menuKey: string): boolean {
    return this.expandedMenu === menuKey;
  }

  /** Sections ouvertes dans le sous-menu module */
  private openModuleSections = new Set<string>();

  toggleModuleMenu(code: string): void {
    if (this.openModuleSections.has(code)) this.openModuleSections.delete(code);
    else this.openModuleSections.add(code);
  }

  isModuleMenuExpanded(code: string): boolean {
    return this.openModuleSections.has(code);
  }

  isModuleMenuActive(menu: MenuTreeItem): boolean {
    if (menu.children?.length) return false;
    const route = menu.formAppl
      ? [menu.formAppl]
      : ['/module', this.activeModule?.code, 'item', menu.codeModu];
    return this.router.isActive(this.router.createUrlTree(route), {
      paths: 'exact', queryParams: 'ignored', fragment: 'ignored', matrixParams: 'ignored'
    });
  }

  navigateModuleMenu(menu: import('../../core/services/active-module.service').MenuTreeItem): void {
    if (menu.children && menu.children.length > 0) {
      this.toggleModuleMenu(menu.codeModu);
      return;
    }
    if (menu.formAppl) {
      this.router.navigate([menu.formAppl]);
    } else {
      this.router.navigate(['/module', this.activeModule?.code, 'item', menu.codeModu]);
    }
  }

  /** Retourne true si le menu doit être visible pour le profilAgent courant */
  canSeeMenu(menuKey: string): boolean {
    if (menuKey === 'rc-audit') return this.userSession?.profilAgent === 'ADMINISTRATEUR';
    if (menuKey === 'avenants') {
      const menu = this.menuItems.find(item => item.menuKey === menuKey);
      return this.canSeeMenu('attestations') && !!menu?.children.some(child => this.canSeeChild(child.childKey));
    }
    const p = this.userSession?.profilAgent;

    // Pas de profilAgent → montrer tout (enrichissement pas encore reçu ou user non-PAYLOAD)
    if (!p) return true;

    const rules: Record<string, string[]> = {
      'dashboard':         ['CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'dashboard-payload': ['CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'attestations':      ['PRODUCTEUR', 'SUPER_PRODUCTEUR', 'CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'historique':        ['PRODUCTEUR', 'SUPER_PRODUCTEUR', 'CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'stock':             ['CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'admin-agences':     ['ADMINISTRATEUR'],
      'utilisateurs':      ['ADMINISTRATEUR'],
      'parametres':        ['ADMINISTRATEUR'],
    };
    // Clé non répertoriée → toujours visible
    return rules[menuKey]?.includes(p) ?? true;
  }

  // ── Module actif ─────────────────────────────────────────────
  activeModule: ActiveModule | null = null;
  moduleAccordionOpen = true; // ouvert par défaut
  private moduleSub?: Subscription;

  // Mis en cache (pas un getter) : recalculé uniquement quand activeModule change
  // réellement (voir ngOnInit). Un getter recalculé à chaque cycle de détection de
  // changement recrée de nouveaux objets à chaque fois, ce qui force Angular à détruire
  // et reconstruire tout le sous-arbre *ngFor en boucle (visible comme un clignotement
  // au rythme du timer du header) — même si le contenu affiché est identique.
  activeModuleMenus: MenuTreeItem[] = [];

  private computeActiveModuleMenus(activeModule: ActiveModule | null): MenuTreeItem[] {
    if (!activeModule) return [];
    const code = activeModule.code;
    if (STATIC_OVERRIDE_MODULES.has(code)) return STATIC_MODULE_MENUS[code] ?? [];
    const sanitize = (items: MenuTreeItem[]): MenuTreeItem[] =>
      items
        .filter(m => typeof m.label === 'string' && m.label.trim() !== '')
        .map(m => ({ ...m, children: sanitize(m.children ?? []) }));
    const oracle = sanitize(activeModule.menus ?? []);
    // "Contenu réel" = plusieurs items, ou un item avec des enfants (ex: accès restreint
    // à une seule option, enrichi d'un enfant réel côté backend). Un seul item sans enfant
    // = réponse Oracle trop pauvre pour ce menu (ex: Administration) → liste statique.
    const hasRealContent = oracle.length > 1 || oracle.some(m => m.children.length > 0);
    if (hasRealContent) return oracle;
    return STATIC_MODULE_MENUS[code] ?? oracle;
  }

  /** Libellé sûr : certains libellés Oracle (ex: "HISTORIQUE") coïncident avec un espace
   *  de noms i18n existant ailleurs (objet imbriqué, pas une chaîne) — ngx-translate
   *  renvoie alors l'objet, affiché "[object Object]". On garde le libellé brut si la
   *  traduction ne renvoie pas une chaîne. */
  safeLabel(label: string): string {
    if (!label) return label;
    const t = this.translate.instant(label);
    return typeof t === 'string' ? t : label;
  }

  trackByCodeModu(_index: number, item: MenuTreeItem): string {
    return item.codeModu;
  }

  goHome(): void {
    this.activeModuleService.clear();
    this.router.navigate(['/home']);
  }

  // ── Alerte stock ─────────────────────────────────────────────
  alerteStock: 'NORMAL' | 'NON_INITIALISE' | 'ALERTE' | 'UNKNOWN' | 'CRITIQUE' | 'RUPTURE' | null = null;
  private stockSub?: Subscription;
  private stockMonitorSub?: Subscription;
  stockRemaining:number|null=null;
  private sessionSub?: Subscription;

  constructor(
    private authService:         AuthService,
    private stockService:        StockService,
    private stockMonitor:        StockMonitorService,
    private activeModuleService: ActiveModuleService,
    private router: Router,
    private translate: TranslateService
  ) {
    // Ferme le menu ouvert lors d'une navigation (clic sur un item enfant)
    this.router.events.pipe(filter(e => e instanceof NavigationEnd))
      .subscribe(() => {
        // On garde le menu parent ouvert pour que l'item actif reste visible
        // (l'utilisateur voit toujours dans quel module il est)
      });
  }

  ngOnInit(): void {
    if (this.user) {
      this.imagePath = this.user.profileImageUrl ?? 'img/user2-160x160.jpg';
    } else {
      this.imagePath = 'img/user2-160x160.jpg';
    }

    this.moduleSub = this.activeModuleService.activeModule$.subscribe(m => {
      this.activeModule = m;
      this.activeModuleMenus = this.computeActiveModuleMenus(m);
      if (m) this.moduleAccordionOpen = true; // rouvrir à chaque nouveau module
    });

    this.stockMonitorSub=this.stockMonitor.state$.subscribe(state=>{
      this.alerteStock=state ? (state.verified ? state.status as any : 'UNKNOWN') : null;
      this.stockRemaining=state?.verified ? state.remaining : null;
    });
    // Souscription réactive — se met à jour quand enrichProfileAfterLogin() complète
    this.sessionSub = this.authService.currentUser$
      .pipe(distinctUntilChanged((a, b) =>
        a?.profilAgent === b?.profilAgent && a?.profilType === b?.profilType
      ))
      .subscribe(session => {
        this.userSession = session;
        this.profilType  = session?.profilType ?? '';

        // Alerte stock — (re)démarre seulement pour PAYLOAD
        this.stockSub?.unsubscribe();
        if (this.profilType === 'PAYLOAD') {

        }
      });
  }

  ngOnDestroy(): void {
    this.stockSub?.unsubscribe();
    this.stockMonitorSub?.unsubscribe();
    this.sessionSub?.unsubscribe();
    this.moduleSub?.unsubscribe();
  }

  /** Contrôle la visibilité d'un sous-menu par childKey */
  showStockNotice(): void {this.stockMonitor.showNotice();}

  canSeeChild(childKey: string | undefined): boolean {
    if (!childKey) return true;
    const p = this.userSession?.profilAgent;
    if (!p) return true; // profil non encore chargé → montrer tout

    const rules: Record<string, string[]> = {
      'stock-dashboard':       ['CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'stock-liste':           ['ADMINISTRATEUR'],
      'stock-historique':      ['CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'stock-audit':           ['CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'cert-reinstate':        ['PRODUCTEUR', 'SUPER_PRODUCTEUR', 'CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'hist-reinstate':        ['PRODUCTEUR', 'SUPER_PRODUCTEUR', 'CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'cert-suspension':       ['PRODUCTEUR', 'SUPER_PRODUCTEUR', 'CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'cert-annulation':       ['SUPER_PRODUCTEUR', 'CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'cert-resiliation':      ['SUPER_PRODUCTEUR', 'CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'hist-suspensions':      ['PRODUCTEUR', 'SUPER_PRODUCTEUR', 'CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'hist-annulations':      ['SUPER_PRODUCTEUR', 'CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
      'hist-resiliations':     ['SUPER_PRODUCTEUR', 'CHEF_BUREAU_AGENT', 'CHEF_BUREAU_DIRECT_SIEGE', 'ADMINISTRATEUR'],
    };
    return rules[childKey]?.includes(p) ?? true;
  }

  hasPermission(item: MenuItem): boolean  { return true; }
  hasChildPermissions(item: MenuItem): boolean { return true; }
  toggleExpanded(item: MenuItem): void { item.expanded = !item.expanded; }

  menuItems: Array<{
    menuKey: string;
    titleKey: string;
    icon: string;
    route: string;
    profilType: string;
    children: Array<{ titleKey: string; icon: string; route: string; childKey?: string }>;
  }> = [
    {
      menuKey: 'dashboard',
      titleKey: 'SIDEBAR.DASHBOARD',
      icon: 'fas fa-tachometer-alt',
      route: '/dashboard',
      children: [],
      profilType: 'ESPHERE'
    },
    {
      menuKey: 'dashboard-payload',
      titleKey: 'SIDEBAR.DASHBOARD_PAYLOAD',
      icon: 'fas fa-tachometer-alt',
      route: '/dashboard-payload',
      children: [],
      profilType: 'PAYLOAD'
    },
    {
      menuKey: 'attestations',
      titleKey: 'SIDEBAR.ATTESTATIONS',
      icon: 'fas fa-file-contract',
      route: '',
      children: [
        { titleKey: 'SIDEBAR.VALIDATION',  icon: 'pi pi-verified',      route: '/certificates/validation' },
        { titleKey: 'SIDEBAR.PRODUCTIONS', icon: 'fas fa-certificate',  route: '/certificates' },
        { titleKey: 'SIDEBAR.DOWNLOADS',   icon: 'fas fa-file-pdf',     route: '/certificates/downloads' },
      ],
      profilType: 'PAYLOAD'
    },
    {
      menuKey: 'avenants',
      titleKey: 'SIDEBAR.ENDORSEMENTS',
      icon: 'fas fa-file-signature',
      route: '',
      children: [
        { titleKey: 'REINSTATE.MENU', icon: 'fas fa-play-circle', route: '/certificates/mise-en-vigueur', childKey: 'cert-reinstate' },
        { titleKey: 'SIDEBAR.SUSPENSION',  icon: 'fas fa-pause-circle',    route: '/certificates/suspension',  childKey: 'cert-suspension' },
        { titleKey: 'SIDEBAR.ANNULATION',  icon: 'fas fa-times-circle',    route: '/certificates/annulation',  childKey: 'cert-annulation' },
        { titleKey: 'SIDEBAR.RESILIATION', icon: 'fas fa-file-contract',   route: '/certificates/resiliation', childKey: 'cert-resiliation' },
      ],
      profilType: 'PAYLOAD'
    },
    {
      menuKey: 'historique',
      titleKey: 'SIDEBAR.HISTORIQUE',
      icon: 'fas fa-history',
      route: '',
      children: [
        { titleKey: 'REINSTATE.HISTORY_MENU', icon: 'fas fa-play-circle', route: '/historique/mises-en-vigueur', childKey: 'hist-reinstate' },
        { titleKey: 'SIDEBAR.HIST_SUSPENSIONS',  icon: 'fas fa-pause-circle',  route: '/historique/suspensions',  childKey: 'hist-suspensions' },
        { titleKey: 'SIDEBAR.HIST_ANNULATIONS',  icon: 'fas fa-times-circle',  route: '/historique/annulations',  childKey: 'hist-annulations' },
        { titleKey: 'SIDEBAR.HIST_RESILIATIONS', icon: 'fas fa-file-contract', route: '/historique/resiliations', childKey: 'hist-resiliations' },
      ],
      profilType: 'PAYLOAD'
    },
    {
      menuKey: 'stock',
      titleKey: 'SIDEBAR.STOCK',
      icon: 'fas fa-boxes',
      route: '',
      children: [
        { titleKey: 'SIDEBAR.STOCK_DASHBOARD', icon: 'fas fa-chart-pie',      route: '/stock',           childKey: 'stock-dashboard' },
        { titleKey: 'SIDEBAR.STOCK_LIST',      icon: 'fas fa-warehouse',     route: '/stock/liste',      childKey: 'stock-liste' },
        { titleKey: 'SIDEBAR.STOCK_HISTORY',   icon: 'fas fa-history',       route: '/stock/historique', childKey: 'stock-historique' },
        { titleKey: 'SIDEBAR.STOCK_AUDIT',     icon: 'fas fa-balance-scale', route: '/stock/audit',      childKey: 'stock-audit' }
      ],
      profilType: 'PAYLOAD'
    },
    {
      menuKey: 'rc-audit', titleKey: 'RC_AUDIT.MENU', icon: 'fas fa-file-invoice-dollar',
      route: '/certificates/rc-audit', children: [], profilType: 'PAYLOAD'
    },
    {
      menuKey: 'admin-agences',
      titleKey: 'SIDEBAR.AGENCIES',
      icon: 'fas fa-building',
      route: '/admin-agences',
      children: [],
      profilType: 'PAYLOAD'
    },
    {
      menuKey: 'utilisateurs',
      titleKey: 'SIDEBAR.USERS',
      icon: 'fas fa-users',
      route: '',
      children: [
        { titleKey: 'SIDEBAR.USER_LIST',   icon: 'far fa-circle', route: '/users' },
        { titleKey: 'SIDEBAR.ROLES',       icon: 'far fa-circle', route: '/role' },
        { titleKey: 'SIDEBAR.PERMISSIONS', icon: 'far fa-circle', route: '/permission' }
      ],
      profilType: ''
    },
    {
      menuKey: 'parametres',
      titleKey: 'SIDEBAR.SETTINGS',
      icon: 'fas fa-cogs',
      route: '',
      children: [
        { titleKey: 'SIDEBAR.GENERAL',  icon: 'far fa-circle', route: '/general' },
        { titleKey: 'SIDEBAR.SECURITY', icon: 'far fa-circle', route: '/security' }
      ],
      profilType: ''
    }
  ];
}
