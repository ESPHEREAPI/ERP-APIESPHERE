import { Component, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { HttpClient } from '@angular/common/http';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { Subject, takeUntil } from 'rxjs';
import { ActiveModuleService, ActiveModule, MenuTreeItem } from '../../core/services/active-module.service';

// Modules qui utilisent TOUJOURS les menus statiques (ignorent Oracle)
const STATIC_OVERRIDE_MODULES = new Set(['ref_adp_insurance', 'adp_insurance', 'insured_management', 'agency_accounting', 'ref_A_TIRD', 'ref_auto_insurance']);

// ── Fallback statique identique à la sidebar ──────────────────────────────────
function mk(codeModu: string, label: string, ordre: number, route?: string, children: MenuTreeItem[] = []): MenuTreeItem {
  return { codeModu, menuAsso: null, label, formAppl: route ?? null, ordre, children };
}

const MODULE_META: Record<string, { title: string; icon: string }> = {
  admin:              { title: 'Administration',       icon: 'fas fa-cogs' },
  settings:           { title: 'Paramètres',           icon: 'fas fa-tools' },
  auto_insurance:     { title: 'Assurance Auto',          icon: 'fas fa-car' },
  ref_auto_insurance: { title: 'Référentiel Auto',        icon: 'fas fa-car-alt' },
  A_TIRD:             { title: 'TIRD / Flotte',        icon: 'fas fa-sync-alt' },
  adp_insurance:      { title: 'Assurance ADP',         icon: 'fas fa-shield-alt' },
  ref_adp_insurance:  { title: 'Référentiel ADP-Non Vie', icon: 'fas fa-layer-group' },
  insured_management: { title: 'Gestion des Assurés',  icon: 'fas fa-users' },
  ref_A_TIRD:         { title: 'Référentiel TIRD',        icon: 'fas fa-database' },
  ird_insurance:      { title: 'IRD',                  icon: 'fas fa-hospital' },
  transport:          { title: 'Transport',             icon: 'fas fa-truck' },
  credit_caution:     { title: 'Crédit & Caution',     icon: 'fas fa-credit-card' },
  agriculture:        { title: 'Agriculture',           icon: 'fas fa-seedling' },
  general_accounting: { title: 'Comptabilité Générale',icon: 'fas fa-calculator' },
  agency_accounting:  { title: 'Comptabilité Agence',  icon: 'fas fa-balance-scale' },
  reporting:          { title: 'Reporting',             icon: 'fas fa-chart-bar' },
};

const STATIC_MODULE_MENUS: Record<string, MenuTreeItem[]> = {
  admin: [
    mk('ADM01', 'Postes de travail',                    1),
    mk('ADM02', 'Profils Utilisateurs',                 2),
    mk('ADM03', 'Entités de gestion',                   3),
    mk('ADM04', 'Paramétrage des devises/Cours',        4),
    mk('ADM05', 'Clôtures Techniques',                  5),
    mk('ADM06', 'Clôtures Automatique',                 6),
    mk('ADM07', 'Init. registres de production',        7),
    mk('ADM08', 'Init. registres des sinistres',        8),
    mk('ADM09', 'Init. Numérotation Assuré',            9),
    mk('ADM10', 'Réservation Numéro Police',            10),
    mk('ADM11', 'Paramétrage Zones Obligatoires',       11),
    mk('ADM12', 'Structures des Menus',                 12),
    mk('ADM13', 'Rôles et Droits d\'accès',            13),
    mk('ADM14', 'Changement du Mot de Passe',          14),
    mk('ADM15', 'Société',                              15),
  ],
  insured_management: [
    mk('INS01', 'INSURED.ASSURES', 1, undefined, [
      mk('INS01_01', 'INSURED.QUALITES',                1),
      mk('INS01_02', 'INSURED.PROFESSIONS',             2),
      mk('INS01_03', 'INSURED.ACTIVITES',               3),
      mk('INS01_04', 'INSURED.STATUTS_SOCIO',          4),
      mk('INS01_05', 'INSURED.REGIONS_VILLES',         5),
      mk('INS01_06', 'INSURED.QUARTIERS_SECTEURS',     6),
      mk('INS01_07', 'INSURED.ASSURES_ITEM',           7),
      mk('INS01_08', 'INSURED.ASSURES_MAJ',            8),
      mk('INS01_09', 'INSURED.ASSURES_CONSULTATION',   9),
      mk('INS01_10', 'INSURED.PROSPECTS_CONSULTATION', 10),
      mk('INS01_11', 'INSURED.REGROUPEMENT_DOUBLES',   11),
      mk('INS01_12', 'INSURED.FUSION_DOUBLES',         12),
      mk('INS01_13', 'INSURED.CONVENTIONS',            13),
      mk('INS01_14', 'INSURED.RECHERCHE_MULTICRITERES',14),
    ]),
  ],
  adp_insurance: (() => {
    const prod = (p: string) => [
      mk(`${p}P01`,'ADPINS.AFF_NOUVELLES_NORMAL',         1),
      mk(`${p}P02`,'ADPINS.AFF_NOUVELLES_FORCAGE',        2),
      mk(`${p}P03`,'ADPINS.AFF_NOUVELLES_DIFFERE',        3),
      mk(`${p}P04`,'ADPINS.AVENANTS_NORMAL',              4),
      mk(`${p}P05`,'ADPINS.AVENANTS_FORCAGE',             5),
      mk(`${p}P06`,'ADPINS.PRODUCTION_CONSULTATION',      6),
      mk(`${p}P07`,'ADPINS.MODIFICATION_SMP',             7),
      mk(`${p}P08`,'ADPINS.ANNULATION_ACTES',             8),
      mk(`${p}P09`,'ADPINS.DEVALIDATION_ACTES',           9),
      mk(`${p}P10`,'ADPINS.ORDRE_ENCAISSEMENTS',          10),
      mk(`${p}P11`,'ADPINS.REDRESSEMENT_QUITTANCE',       11),
      mk(`${p}P12`,'ADPINS.ENCAISSEMENTS_SAISIE',         12),
      mk(`${p}P13`,'ADPINS.ENCAISSEMENTS_ANNULATION',     13),
      mk(`${p}P14`,'ADPINS.ENCAISSEMENTS_CONSULTATION',   14),
      mk(`${p}P15`,'ADPINS.ORD_ECHEANCES',                15),
      mk(`${p}P16`,'ADPINS.ECHEANCIER_PAIEMENT',          16),
      mk(`${p}P17`,'ADPINS.ENCAISSEMENT_ECHEANCES',       17),
      mk(`${p}P18`,'ADPINS.ECHEANCIER_ENCAISSEMENTS_SV',  18),
      mk(`${p}P19`,'ADPINS.ECHEANCIER_ENCAISSEMENTS_C',   19),
      mk(`${p}P20`,'ADPINS.SALAIRES_VERSEMENTS',          20),
    ];
    const sinStd = (p: string) => [
      mk(`${p}S01`,'ADPINS.SINISTRES_SUIVI',         1),
      mk(`${p}S02`,'ADPINS.SINISTRES_CONSULTATION',  2),
      mk(`${p}S03`,'ADPINS.EVENEMENTS_CONSULTATION', 3),
      mk(`${p}S04`,'ADPINS.INSTANCES_JUDICIAIRES',   4),
      mk(`${p}S05`,'ADPINS.INSTANCES_JUDICIAIRES_C', 5),
      mk(`${p}S06`,'ADPINS.REGLEMENTS_ITEM',         6),
      mk(`${p}S07`,'ADPINS.ENCAISSEMENTS_RECOURS',   7),
    ];
    const sinSante = (p: string) => [
      mk(`${p}S01`,'ADPINS.PRISE_CHARGE_MALADIE',       1),
      mk(`${p}S02`,'ADPINS.REMBOURSEMENT_MALADIE',      2),
      mk(`${p}S03`,'ADPINS.REGLEMENT_BORDEREAU_MALADIE',3),
      mk(`${p}S04`,'ADPINS.FACTURE_TIERS_PAYANTS',      4),
      mk(`${p}S05`,'ADPINS.REGLEMENT_FACTURE_TIERS',    5),
      mk(`${p}S06`,'ADPINS.SINISTRES_SUIVI',            6),
      mk(`${p}S07`,'ADPINS.SINISTRES_CONSULTATION',     7),
      mk(`${p}S08`,'ADPINS.EVENEMENTS_CONSULTATION',    8),
      mk(`${p}S09`,'ADPINS.INSTANCES_JUDICIAIRES',      9),
      mk(`${p}S10`,'ADPINS.INSTANCES_JUDICIAIRES_C',    10),
      mk(`${p}S11`,'ADPINS.REGLEMENTS_ITEM',            11),
      mk(`${p}S12`,'ADPINS.ENCAISSEMENTS_RECOURS',      12),
    ];
    const hist = (p: string) => [
      mk(`${p}H01`,'ADPINS.AFF_NOUVELLES_HISTORIQUE', 1),
      mk(`${p}H02`,'ADPINS.AVENANTS_HISTORIQUE',      2),
      mk(`${p}H03`,'ADPINS.SINISTRES_HISTORIQUE',     3),
      mk(`${p}H04`,'ADPINS.REGLEMENTS_HISTORIQUE',    4),
      mk(`${p}H05`,'ADPINS.ENCAISSEMENTS_HISTORIQUE', 5),
    ];
    return [
      mk('ADPINS01','ADPINS.ACCIDENTS_CORPORELS', 1, undefined, [
        mk('ADPINS01_PROD','ADPINS.PRODUCTION', 1, undefined, prod('AI01_')),
        mk('ADPINS01_SIN', 'ADPINS.SINISTRES',  2, undefined, sinStd('AI01_')),
        mk('ADPINS01_HIST','ADPINS.HISTORIQUE',  3, undefined, hist('AI01_')),
      ]),
      mk('ADPINS02','ADPINS.SANTE_GROUPE', 2, undefined, [
        mk('ADPINS02_PROD','ADPINS.PRODUCTION', 1, undefined, prod('AI02_')),
        mk('ADPINS02_SIN', 'ADPINS.SINISTRES',  2, undefined, sinSante('AI02_')),
        mk('ADPINS02_HIST','ADPINS.HISTORIQUE',  3, undefined, hist('AI02_')),
      ]),
      mk('ADPINS03','ADPINS.ASSURANCE_VOYAGE', 3, undefined, [
        mk('ADPINS03_PROD','ADPINS.PRODUCTION', 1, undefined, prod('AI03_')),
        mk('ADPINS03_SIN', 'ADPINS.SINISTRES',  2, undefined, sinStd('AI03_')),
        mk('ADPINS03_HIST','ADPINS.HISTORIQUE',  3, undefined, hist('AI03_')),
      ]),
      mk('ADPINS04','ADPINS.AUTRES_ASSURANCES', 4, undefined, [
        mk('ADPINS04_SIN', 'ADPINS.SINISTRES',  1, undefined, sinStd('AI04_')),
        mk('ADPINS04_HIST','ADPINS.HISTORIQUE',  2, undefined, hist('AI04_')),
      ]),
      mk('ADPINS05','ADPINS.REGLEMENTS', 5),
      mk('ADPINS06','ADPINS.TRAITEMENT', 6, undefined, [
        mk('ADPINS06_01','ADPINS.STOCK_ATTESTATION',       1),
        mk('ADPINS06_02','ADPINS.AUTORISATION_REGLEMENT',  2),
        mk('ADPINS06_03','ADPINS.MAJ_BAREME',              3),
        mk('ADPINS06_04','ADPINS.COURS_CHANGE',            4),
        mk('ADPINS06_05','ADPINS.RECHERCHE_MULTICRITERES', 5),
      ]),
      mk('ADPINS07','ADPINS.EDITIONS',         7),
      mk('ADPINS08','ADPINS.APPL_SPECIFIQUES', 8),
    ];
  })(),
  ref_adp_insurance: [
    mk('ADP01', 'ADP.PRODUITS',         1, undefined, [
      mk('ADP01_01', 'ADP.CLASSES_ASSURANCE',             1),
      mk('ADP01_02', 'ADP.BRANCHES_CATEGORIES',           2),
      mk('ADP01_03', 'ADP.EXCLUSIONS_GARANTIES',          3),
      mk('ADP01_04', 'ADP.DEPENDANCE_GARANTIES',          4),
      mk('ADP01_05', 'ADP.CONDITIONS_GARANTIE',           5),
      mk('ADP01_06', 'ADP.DUREES_COUVERTURE',             6),
      mk('ADP01_07', 'ADP.DUREES_POSSIBLES_GARANTIE',     7),
      mk('ADP01_08', 'ADP.OPTIONS_COUVERTURE',            8),
      mk('ADP01_09', 'ADP.GARANTIES_OPTION_COUVERTURE',   9),
      mk('ADP01_10', 'ADP.REASSURANCE_PRODUCTION',        10),
      mk('ADP01_11', 'ADP.BRANCHE_REASSURANCE',           11),
      mk('ADP01_12', 'ADP.CLASSES_RISQUE',                12),
    ]),
    mk('ADP02', 'ADP.PRODUCTION',       2, undefined, [
      mk('ADP02_01', 'ADP.REGISTRES',                        1),
      mk('ADP02_02', 'ADP.TYPES_QUITTANCES',                 2),
      mk('ADP02_03', 'ADP.FRACTIONNEMENT_PRIME',             3),
      mk('ADP02_04', 'ADP.FRACTIONNEMENT_PRIME_CATEGORIE',   4),
      mk('ADP02_05', 'ADP.MODES_PAIEMENT',                   5),
      mk('ADP02_06', 'ADP.AVENANTS',                         6),
      mk('ADP02_07', 'ADP.RELANCE',                          7),
      mk('ADP02_08', 'ADP.PARAMETRAGE_BENEFICIAIRES',        8),
      mk('ADP02_09', 'ADP.FRAIS_GESTION',                    9),
      mk('ADP02_10', 'ADP.TAXES_COMMISSIONS',                10),
      mk('ADP02_11', 'ADP.REGIONS_VILLES',                   11),
      mk('ADP02_12', 'ADP.COLONNES_ETAT_BORDERAUX',          12),
      mk('ADP02_13', 'ADP.NATURE_DOCUMENT',                  13),
      mk('ADP02_14', 'ADP.TYPE_DOCUMENT',                    14),
      mk('ADP02_15', 'ADP.TYPE_DOCUMENT_CATEGORIE',          15),
      mk('ADP02_16', 'ADP.GESTION_STOCK_DOCUMENT',           16),
      mk('ADP02_17', 'ADP.STOCK_ATTESTATIONS',               17),
      mk('ADP02_18', 'ADP.CONSULTATION_STOCK_DOCUMENT',      18),
      mk('ADP02_19', 'ADP.STRUCTURE_IMPORT_RISQUES',         19),
      mk('ADP02_20', 'ADP.STRUCTURE_IMPORT_MEMBRES',         20),
      mk('ADP02_21', 'ADP.PARAMETRES_ETATS_PRODUCTION',      21),
    ]),
    mk('ADP03', 'ADP.SINISTRES',        3, undefined, [
      mk('ADP03_01', 'ADP.REGISTRES_SINISTRES',              1),
      mk('ADP03_02', 'ADP.SORTS_SINISTRES',                  2),
      mk('ADP03_03', 'ADP.NATURES_SINISTRES',                3),
      mk('ADP03_04', 'ADP.NATURES_SINISTRES_CATEGORIE',      4),
      mk('ADP03_05', 'ADP.CAUSES_SINISTRES',                 5),
      mk('ADP03_06', 'ADP.CAUSES_SINISTRES_CATEGORIE',       6),
      mk('ADP03_07', 'ADP.EVENEMENTS_GARANTIS',              7),
      mk('ADP03_08', 'ADP.EVENEMENTS_GARANTIS_CATEGORIE',    8),
      mk('ADP03_09', 'ADP.CARACTERISTIQUES_SINISTRES',       9),
      mk('ADP03_10', 'ADP.MOTIFS_REJETS',                    10),
      mk('ADP03_11', 'ADP.DELAI_ATTENTE',                    11),
      mk('ADP03_12', 'ADP.EVENEMENTS_SUIVI',                 12),
      mk('ADP03_13', 'ADP.CONTROLE_EVALUATION',              13),
      mk('ADP03_14', 'ADP.PARAMETRAGE_DOUBLE_EFFET',         14),
      mk('ADP03_15', 'ADP.PARAMETRAGE_DEPOT_FACTURE',        15),
      mk('ADP03_16', 'ADP.REGLEMENTS',                       16),
      mk('ADP03_17', 'ADP.ACTIONS',                          17),
      mk('ADP03_18', 'ADP.INSTANCES_JUDICIAIRES',            18),
      mk('ADP03_19', 'ADP.PARAMETRES_ETATS_SINISTRES',       19),
    ]),
    mk('ADP04', 'ADP.TARIFS',           4, undefined, [
      mk('ADP04_01', 'ADP.TYPES_TARIFS',                         1),
      mk('ADP04_02', 'ADP.TYPES_TARIFS_CATEGORIE',               2),
      mk('ADP04_03', 'ADP.UNITES_CARACTERISTIQUES',              3),
      mk('ADP04_04', 'ADP.RELATIONS_CARACTERISTIQUES',           4),
      mk('ADP04_05', 'ADP.RELATIONS_CARACTERISTIQUES_SINISTRE',  5),
      mk('ADP04_06', 'ADP.CONDITIONS_CARACTERISTIQUES',          6),
      mk('ADP04_07', 'ADP.CARACTERISTIQUES_EDITIONS',            7),
      mk('ADP04_08', 'ADP.CARACTERISTIQUES_RUBRIQUES_EDITIONS',  8),
      mk('ADP04_09', 'ADP.FORCAGE_PRIME_ZERO',                   9),
      mk('ADP04_10', 'ADP.REDUCTION_COMMERCIALE',                10),
      mk('ADP04_11', 'ADP.REDUCTION_GROUPE',                     11),
      mk('ADP04_12', 'ADP.PRESTATIONS',                          12),
      mk('ADP04_13', 'ADP.PRESTATIONS_RUBRIQUES',                13),
      mk('ADP04_14', 'ADP.BAREME_MALADIE',                       14),
      mk('ADP04_15', 'ADP.MODELES_PRESTATIONS',                  15),
      mk('ADP04_16', 'ADP.NATURES_OPERATIONS',                   16),
      mk('ADP04_17', 'ADP.NATURES_MALADIES',                     17),
      mk('ADP04_18', 'ADP.PARAMETRAGES_MEDICAMENTS',             18),
      mk('ADP04_19', 'ADP.MODELE_EXCLUSION_MALADIE',             19),
      mk('ADP04_20', 'ADP.ASSISTANCE_VOYAGE',                    20),
      mk('ADP04_21', 'ADP.TARIF_TABLEAU',                        21),
      mk('ADP04_22', 'ADP.TABLES_COMMUTATION',                   22),
      mk('ADP04_23', 'ADP.CHARGEMENT_TABLES_COMMUTATION',        23),
      mk('ADP04_24', 'ADP.TARIF_LECTURE_DIRECTE',                24),
      mk('ADP04_25', 'ADP.TARIF_PRODUCTION',                     25),
      mk('ADP04_26', 'ADP.METHODE_CALCUL_SINISTRE',              26),
    ]),
    mk('ADP05', 'ADP.ENTITES_EXTERNES', 5, undefined, [
      mk('ADP05_01', 'ADP.TYPES_INTERMEDIAIRES',     1),
      mk('ADP05_02', 'ADP.INTERMEDIAIRES',           2),
      mk('ADP05_03', 'ADP.TYPES_APPORTEURS',         3),
      mk('ADP05_04', 'ADP.APPORTEURS',               4),
      mk('ADP05_05', 'ADP.NATURES_AUXILIAIRES',      5),
      mk('ADP05_06', 'ADP.AUXILIAIRES_BENEFICIAIRES',6),
      mk('ADP05_07', 'ADP.BANQUES',                  7),
      mk('ADP05_08', 'ADP.CAISSES',                  8),
    ]),
  ],
  agency_accounting: [
    mk('CA01', 'CPTA.REFERENTIEL', 1, undefined, [
      mk('CA01_01', 'CPTA.COMPTES_AGENCES',          1),
      mk('CA01_02', 'CPTA.EMETTEURS_BENEFICIAIRES',  2),
      mk('CA01_03', 'CPTA.BANQUES',                  3),
      mk('CA01_04', 'CPTA.CAISSES',                  4),
      mk('CA01_05', 'CPTA.MODES_PAIEMENT',           5),
      mk('CA01_06', 'CPTA.RUBRIQUES_BUDGET',         6),
      mk('CA01_07', 'CPTA.TYPE_MVT_FC',              7),
      mk('CA01_08', 'CPTA.TAUX_RETENUE',             8),
    ]),
    mk('CA02', 'CPTA.COMPTA_AGENCE', 2, undefined, [
      mk('CA02_01', 'CPTA.GENERER_FEUILLE_CAISSE',       1),
      mk('CA02_02', 'CPTA.FEUILLE_CAISSE_AGENCE',        2),
      mk('CA02_03', 'CPTA.ENCAISSEMENT_FEUILLE_SIEGE',   3),
      mk('CA02_04', 'CPTA.BORDEREAUX_COMMISSIONS',       4),
      mk('CA02_05', 'CPTA.BORD_COMMISSIONS_APPORTEUR',   5),
      mk('CA02_06', 'CPTA.BORD_COMMISSIONS_COLLECTEUR',  6),
      mk('CA02_07', 'CPTA.REGLEMENT_COMM_APPORTEUR',     7),
      mk('CA02_08', 'CPTA.BORDEREAUX_COASSURANCES',      8),
      mk('CA02_09', 'CPTA.REGLEMENT_FEUILLE_SIEGE',      9),
      mk('CA02_10', 'CPTA.RAPPROCHEMENT_SINISTRES',      10),
      mk('CA02_11', 'CPTA.RAPPROCHEMENT_RECOURS',        11),
      mk('CA02_12', 'CPTA.BORDEREAUX_RISTOURNES',        12),
    ]),
    mk('CA03', 'CPTA.DEPENSES_RECETTES', 3, undefined, [
      mk('CA03_01', 'CPTA.CAISSE_SAISIE_RECU',           1),
      mk('CA03_02', 'CPTA.LETTRAGE_RECUS',               2),
      mk('CA03_03', 'CPTA.RECETTES_SAISIE',              3),
      mk('CA03_04', 'CPTA.RECETTES_VALIDATION',          4),
      mk('CA03_05', 'CPTA.RECETTES_ANNULATION',          5),
      mk('CA03_06', 'CPTA.RECETTES_CONSULTATION',        6),
      mk('CA03_07', 'CPTA.LISTE_RECETTES_PERIODE',       7),
      mk('CA03_08', 'CPTA.TOUTES_RECETTES_LISTE',        8),
      mk('CA03_09', 'CPTA.LISTE_RECUS_TECH_PERIODE',     9),
      mk('CA03_10', 'CPTA.FICHE_DEPENSE_ORDRE',          10),
      mk('CA03_11', 'CPTA.FICHE_DEPENSE_SAISIE',         11),
      mk('CA03_12', 'CPTA.FICHE_DEPENSE_VALIDATION',     12),
      mk('CA03_13', 'CPTA.FICHE_DEPENSE_ANNULATION',     13),
      mk('CA03_14', 'CPTA.FICHE_DEPENSE_CONSULTATION',   14),
      mk('CA03_15', 'CPTA.LISTE_DEPENSES_PERIODE',       15),
      mk('CA03_16', 'CPTA.TOUTES_DEPENSES_LISTE',        16),
      mk('CA03_17', 'CPTA.BORDEREAUX_VERSEMENTS',        17),
      mk('CA03_18', 'CPTA.VIREMENTS',                    18),
      mk('CA03_19', 'CPTA.SITUATION_PROVISIONS',         19),
      mk('CA03_20', 'CPTA.SITUATION_SOLDES_TRESORERIE',  20),
      mk('CA03_21', 'CPTA.SITUATION_CAISSE',             21),
      mk('CA03_22', 'CPTA.CLOTURE_JOURNEE',              22),
    ]),
    mk('CA04', 'CPTA.REGLEMENTS', 4, undefined, [
      mk('CA04_01', 'CPTA.BORD_REGL_SINISTRE_INSTANCE',  1),
      mk('CA04_02', 'CPTA.BORD_RECOURS_INSTANCE',        2),
      mk('CA04_03', 'CPTA.REGL_SINISTRE_VALIDATION_LOT', 3),
      mk('CA04_04', 'CPTA.IMPRESSION_LETTRES_CHEQUE',    4),
      mk('CA04_05', 'CPTA.REGLEMENTS_SINI_VALIDES',      5),
      mk('CA04_06', 'CPTA.RECOURS_VALIDES',              6),
      mk('CA04_07', 'CPTA.LISTE_REGLEMENTS_SINISTRES',   7),
      mk('CA04_08', 'CPTA.AVANCES_ANNULATION',           8),
      mk('CA04_09', 'CPTA.AVANCES_CONSULTATION',         9),
    ]),
    mk('CA05', 'CPTA.CONSULTATIONS', 5, undefined, [
      mk('CA05_01', 'CPTA.CONSULT_BRANCHE_AUTO', 1, undefined, [
        mk('CA05_01_01', 'CPTA.PRODUCTION_CONSULTATION',          1),
        mk('CA05_01_02', 'CPTA.PRODUCTION_FLOTTE_CONSULTATION',   2),
        mk('CA05_01_03', 'CPTA.VEHICULES_CONSULTATION',           3),
        mk('CA05_01_04', 'CPTA.ENCAISSEMENTS_CONSULTATION',       4),
        mk('CA05_01_05', 'CPTA.ECHEANCIER_ENCAISSEMENTS_CONSULT', 5),
        mk('CA05_01_06', 'CPTA.SINISTRES_CONSULTATION',           6),
        mk('CA05_01_07', 'CPTA.TIERS_CONSULTATION',               7),
        mk('CA05_01_08', 'CPTA.REGLEMENTS_CONSULTATION',          8),
        mk('CA05_01_09', 'CPTA.ENCAISSEMENTS_RECOURS_CONSULT',    9),
        mk('CA05_01_10', 'CPTA.BORDEREAU_HONORAIRES',             10),
        mk('CA05_01_11', 'CPTA.LISTE_REGL_VALIDES_CONSULT',       11),
        mk('CA05_01_12', 'CPTA.LISTE_ENCAISS_VALIDES_CONSULT',    12),
      ]),
      mk('CA05_02', 'CPTA.CONSULT_BRANCHES_IRDT', 2),
      mk('CA05_03', 'CPTA.CONSULT_BRANCHES_ADP',  3),
    ]),
    mk('CA06', 'CPTA.EDITIONS_AGENCE', 6, undefined, [
      mk('CA06_01', 'CPTA.SITUATION_COMPTE_INTERMEDIAIRE', 1),
      mk('CA06_02', 'CPTA.COMMISSIONS_PAYEES',             2),
      mk('CA06_03', 'CPTA.COMMISSIONS_A_PAYER',            3),
      mk('CA06_04', 'CPTA.COMMISSIONS_PAYEES_BRANCHE',     4),
      mk('CA06_05', 'CPTA.COMMISSIONS_A_PAYER_BRANCHE',    5),
      mk('CA06_06', 'CPTA.SITUATION_ARRIERES',             6),
      mk('CA06_07', 'CPTA.DETAIL_ARRIERES_BRANCHE',        7),
    ]),
    mk('CA07', 'CPTA.EDITIONS_DEP_REC', 7, undefined, [
      mk('CA07_01', 'CPTA.EDITION_RECETTES',          1),
      mk('CA07_02', 'CPTA.EDITION_DEPENSES',          2),
      mk('CA07_03', 'CPTA.EDITION_REQUETES_EXCEL',    3),
      mk('CA07_04', 'CPTA.ETAT_VIREMENTS_PERIODIQUE', 4),
      mk('CA07_05', 'CPTA.CERTIFICAT_RETENUE',        5),
      mk('CA07_06', 'CPTA.DECLARATION_RETENUE',       6),
      mk('CA07_07', 'CPTA.ETAT_SITUATION_FINANCIERE', 7),
    ]),
  ],
  ref_auto_insurance: [
    mk('RA01', 'RAUTO.PRODUITS', 1, undefined, [
      mk('RA01_01', 'RAUTO.CLASSES_ASSURANCE',            1),
      mk('RA01_02', 'RAUTO.BRANCHES_CATEGORIES',          2),
      mk('RA01_03', 'RAUTO.EXCLUSIONS_GARANTIES',         3),
      mk('RA01_04', 'RAUTO.DEPENDANCE_GARANTIES',         4),
      mk('RA01_05', 'RAUTO.CONDITIONS_GARANTIE',          5),
      mk('RA01_06', 'RAUTO.DUREES_COUVERTURE',            6),
      mk('RA01_07', 'RAUTO.DUREES_MINIMALES_GARANTIES',   7),
      mk('RA01_08', 'RAUTO.DUREES_POSSIBLES_GARANTIE',    8),
      mk('RA01_09', 'RAUTO.DUREES_POSSIBLES_GENRE_USAGE', 9),
      mk('RA01_10', 'RAUTO.OPTIONS_COUVERTURE',           10),
      mk('RA01_11', 'RAUTO.GARANTIES_OPTION_COUVERTURE',  11),
      mk('RA01_12', 'RAUTO.REASSURANCE_PRODUCTION',       12),
      mk('RA01_13', 'RAUTO.BRANCHE_REASSURANCE',          13),
      mk('RA01_14', 'RAUTO.CLASSES_RISQUE',               14),
    ]),
    mk('RA02', 'RAUTO.PRODUCTION', 2, undefined, [
      mk('RA02_01', 'RAUTO.REGISTRES',                  1),
      mk('RA02_02', 'RAUTO.TYPES_QUITTANCES',           2),
      mk('RA02_03', 'RAUTO.FRACTIONNEMENT_PRIME',       3),
      mk('RA02_04', 'RAUTO.FRACTIONNEMENT_PRIME_CAT',   4),
      mk('RA02_05', 'RAUTO.MODES_PAIEMENT',             5),
      mk('RA02_06', 'RAUTO.AVENANTS', 6, undefined, [
        mk('RA02_06_01', 'RAUTO.TYPES_AVENANTS',              1),
        mk('RA02_06_02', 'RAUTO.AGENCEMENT_ACTES',            2),
        mk('RA02_06_03', 'RAUTO.REGLES_ACCES',                3),
        mk('RA02_06_04', 'RAUTO.RISTOURNES_AVENANTS',         4),
        mk('RA02_06_05', 'RAUTO.FORCAGE_PRIME_ZERO',          5),
        mk('RA02_06_06', 'RAUTO.MOTIFS_AVENANTS',             6),
        mk('RA02_06_07', 'RAUTO.MOTIFS_AVENANTS_CATEGORIE',   7),
        mk('RA02_06_08', 'RAUTO.MOTIFS_ANNULATION_DEVAL',     8),
      ]),
      mk('RA02_07', 'RAUTO.FRAIS_GESTION',              7),
      mk('RA02_08', 'RAUTO.ACC_TAXES_COMMISSIONS', 8, undefined, [
        mk('RA02_08_01', 'RAUTO.TC_ACCESSOIRES',                   1),
        mk('RA02_08_02', 'RAUTO.TC_TYPES_TAXES',                   2),
        mk('RA02_08_03', 'RAUTO.TC_REGIMES_TAXES',                 3),
        mk('RA02_08_04', 'RAUTO.TC_TAXES_PRIMES',                  4),
        mk('RA02_08_05', 'RAUTO.TC_TAXES_ACCESSOIRES',             5),
        mk('RA02_08_06', 'RAUTO.TC_TIMBRES_DIMENSION_COUT',        6),
        mk('RA02_08_07', 'RAUTO.TC_TIMBRES_GRADUES',               7),
        mk('RA02_08_08', 'RAUTO.TC_TIMBRES_GRADUES_EXCEPTIONS',    8),
        mk('RA02_08_09', 'RAUTO.TC_EXONERATIONS_TIMBRES',          9),
        mk('RA02_08_10', 'RAUTO.TC_COMMISSIONS_PRIMES',            10),
        mk('RA02_08_11', 'RAUTO.TC_COMMISSIONS_ACCESSOIRES',       11),
        mk('RA02_08_12', 'RAUTO.TC_TAXES_COMMISSIONS',             12),
        mk('RA02_08_13', 'RAUTO.TC_COMMISSIONS_APPORT_PRIMES',     13),
        mk('RA02_08_14', 'RAUTO.TC_COMMISSIONS_APPORT_ACCESS',     14),
        mk('RA02_08_15', 'RAUTO.TC_TAXES_COMMISSIONS_APPORT',      15),
        mk('RA02_08_16', 'RAUTO.TC_COMMISSIONS_ENCAISSEMENTS',     16),
        mk('RA02_08_17', 'RAUTO.TC_MODE_ENCAISS_TAXES',            17),
      ]),
      mk('RA02_09', 'RAUTO.ZONES',                       9),
      mk('RA02_10', 'RAUTO.REGIONS_VILLES',              10),
      mk('RA02_11', 'RAUTO.REFERENCIEL_VEHICULES',       11),
      mk('RA02_12', 'RAUTO.REFERENTIEL_VEH_MATRICULE',   12),
      mk('RA02_13', 'RAUTO.GENRES_AUTOMOBILE',           13),
      mk('RA02_14', 'RAUTO.USAGES_AUTOMOBILE',           14),
      mk('RA02_15', 'RAUTO.SOUS_USAGE_TPV',              15),
      mk('RA02_16', 'RAUTO.PERMIS_CONDUIRE',             16),
      mk('RA02_17', 'RAUTO.NATURE_DOCUMENT',             17),
      mk('RA02_18', 'RAUTO.TYPE_DOCUMENT',               18),
      mk('RA02_19', 'RAUTO.TYPE_DOCUMENT_CATEGORIE',     19),
      mk('RA02_20', 'RAUTO.STOCK_DOCUMENTS',             20),
      mk('RA02_21', 'RAUTO.CONSULTATION_STOCK_DOCUMENT', 21),
      mk('RA02_22', 'RAUTO.GESTION_STOCK_DOCUMENT',      22),
      mk('RA02_23', 'RAUTO.PARAMETRES_ETATS_PRODUCTION', 23),
      mk('RA02_24', 'RAUTO.COLONNES_ETAT_BORDERAUX',     24),
      mk('RA02_25', 'RAUTO.STRUCTURE_IMPORT_RISQUES',    25),
    ]),
    mk('RA03', 'RAUTO.SINISTRES', 3, undefined, [
      mk('RA03_01', 'RAUTO.REGISTRES_SINISTRES',              1),
      mk('RA03_02', 'RAUTO.SORTS_SINISTRES',                  2),
      mk('RA03_03', 'RAUTO.TYPES_LIEUX_SINISTRES',            3),
      mk('RA03_04', 'RAUTO.TYPES_TIERS',                      4),
      mk('RA03_05', 'RAUTO.TYPES_TIERS_CATEGORIE',            5),
      mk('RA03_06', 'RAUTO.NATURES_SINISTRES',                6),
      mk('RA03_07', 'RAUTO.NATURES_SINISTRES_CATEGORIE',      7),
      mk('RA03_08', 'RAUTO.CAUSES_SINISTRES',                 8),
      mk('RA03_09', 'RAUTO.CAUSES_SINISTRES_CATEGORIE',       9),
      mk('RA03_10', 'RAUTO.EVENEMENTS_GARANTIS',              10),
      mk('RA03_11', 'RAUTO.EVENEMENTS_GARANTIS_CATEGORIE',    11),
      mk('RA03_12', 'RAUTO.PROVISIONS_MOYENNES_SINISTRES',    12),
      mk('RA03_13', 'RAUTO.MOTIFS_DEPLACEMENT',               13),
      mk('RA03_14', 'RAUTO.AUTORITES_PV',                     14),
      mk('RA03_15', 'RAUTO.EVENEMENTS_SUIVI',                 15),
      mk('RA03_16', 'RAUTO.REGLEMENTS', 16, undefined, [
        mk('RA03_16_01', 'RAUTO.REGL_MODES_PAIEMENT',   1),
        mk('RA03_16_02', 'RAUTO.TYPES_REGLEMENTS',      2),
        mk('RA03_16_03', 'RAUTO.RUBRIQUES_REGLEMENTS',  3),
        mk('RA03_16_04', 'RAUTO.POUVOIR_REGLEMENT',     4),
        mk('RA03_16_05', 'RAUTO.CONVENTION_SINISTRE',   5),
        mk('RA03_16_06', 'RAUTO.MOTIFS_ANNULATION',     6),
      ]),
      mk('RA03_17', 'RAUTO.INSTANCES_JUDICIAIRES',            17),
      mk('RA03_18', 'RAUTO.PARAMETRES_ETATS_SINISTRES',       18),
    ]),
    mk('RA04', 'RAUTO.TARIFS', 4, undefined, [
      mk('RA04_01', 'RAUTO.TYPE_TARIF_AUTOMOBILE',              1),
      mk('RA04_02', 'RAUTO.TYPES_TARIFS_CATEGORIE',             2),
      mk('RA04_03', 'RAUTO.UNITES_CARACTERISTIQUES',            3),
      mk('RA04_04', 'RAUTO.RELATIONS_CARACT_PRODUCTION',        4),
      mk('RA04_05', 'RAUTO.RELATIONS_CARACT_SINISTRES',         5),
      mk('RA04_06', 'RAUTO.CONDITIONS_CARACTERISTIQUES',        6),
      mk('RA04_07', 'RAUTO.BONUS_MALUS',                        7),
      mk('RA04_08', 'RAUTO.REDUCTION_AUTOMOBILE',               8),
      mk('RA04_09', 'RAUTO.REDUCTION_FLOTTE_AUTOMOBILE',        9),
      mk('RA04_10', 'RAUTO.TARIF_TABLEAU',                      10),
      mk('RA04_11', 'RAUTO.TARIF_PRODUCTION',                   11),
      mk('RA04_12', 'RAUTO.METHODES_CALCUL_SINISTRES',          12),
      mk('RA04_13', 'RAUTO.FORMULES_PT',                        13),
      mk('RA04_14', 'RAUTO.TARIF_AUTO_TABLEAU',                 14),
    ]),
    mk('RA05', 'RAUTO.ENTITES_EXTERNES', 5, undefined, [
      mk('RA05_01', 'RAUTO.TYPES_INTERMEDIAIRES',       1),
      mk('RA05_02', 'RAUTO.INTERMEDIAIRES',             2),
      mk('RA05_03', 'RAUTO.TYPES_APPORTEURS',           3),
      mk('RA05_04', 'RAUTO.APPORTEURS',                 4),
      mk('RA05_05', 'RAUTO.NATURES_AUXILIAIRES',        5),
      mk('RA05_06', 'RAUTO.AUXILIAIRES_BENEFICIAIRES',  6),
      mk('RA05_07', 'RAUTO.BANQUES',                    7),
      mk('RA05_08', 'RAUTO.CAISSES',                    8),
    ]),
  ],
  ref_A_TIRD: [
    mk('RT01', 'RTIRD.PRODUITS', 1, undefined, [
      mk('RT01_01', 'RTIRD.CLASSES_ASSURANCE',           1),
      mk('RT01_02', 'RTIRD.BRANCHES_CATEGORIES',         2),
      mk('RT01_03', 'RTIRD.EXCLUSIONS_GARANTIES',        3),
      mk('RT01_04', 'RTIRD.DEPENDANCE_GARANTIES',        4),
      mk('RT01_05', 'RTIRD.CONDITIONS_GARANTIE',         5),
      mk('RT01_06', 'RTIRD.DUREES_COUVERTURE',           6),
      mk('RT01_07', 'RTIRD.GARANTIES_MINIMALES',         7),
      mk('RT01_08', 'RTIRD.DUREES_POSSIBLES_GARANTIE',   8),
      mk('RT01_09', 'RTIRD.OPTIONS_COUVERTURE',          9),
      mk('RT01_10', 'RTIRD.GARANTIES_OPTION_COUVERTURE', 10),
      mk('RT01_11', 'RTIRD.REASSURANCE_PRODUCTION',      11),
      mk('RT01_12', 'RTIRD.BRANCHE_REASSURANCE',         12),
      mk('RT01_13', 'RTIRD.CLASSES_RISQUE',              13),
    ]),
    mk('RT02', 'RTIRD.PRODUCTION', 2, undefined, [
      mk('RT02_01', 'RTIRD.REGISTRES',                    1),
      mk('RT02_02', 'RTIRD.TYPES_QUITTANCES',             2),
      mk('RT02_03', 'RTIRD.FRACTIONNEMENT_PRIME',         3),
      mk('RT02_04', 'RTIRD.FRACTIONNEMENT_PRIME_CAT',     4),
      mk('RT02_05', 'RTIRD.MODES_PAIEMENT',               5),
      mk('RT02_06', 'RTIRD.AVENANTS', 6, undefined, [
        mk('RT02_06_01', 'RTIRD.TYPES_AVENANTS',            1),
        mk('RT02_06_02', 'RTIRD.AGENCEMENT_ACTES',          2),
        mk('RT02_06_03', 'RTIRD.REGLES_ACCES',              3),
        mk('RT02_06_04', 'RTIRD.RISTOURNES_RESILIATION',    4),
        mk('RT02_06_05', 'RTIRD.FORCAGE_PRIME_ZERO',        5),
        mk('RT02_06_06', 'RTIRD.MOTIFS_AVENANTS',           6),
        mk('RT02_06_07', 'RTIRD.MOTIFS_AVENANTS_CATEGORIE', 7),
        mk('RT02_06_08', 'RTIRD.MOTIFS_ANNULATION_DEVAL',   8),
      ]),
      mk('RT02_07', 'RTIRD.FRAIS_GESTION',                7),
      mk('RT02_08', 'RTIRD.TAXES_COMMISSIONS', 8, undefined, [
        mk('RT02_08_01', 'RTIRD.TC_ACCESSOIRES',                   1),
        mk('RT02_08_02', 'RTIRD.TC_TYPES_TAXES',                   2),
        mk('RT02_08_03', 'RTIRD.TC_REGIMES_TAXES',                 3),
        mk('RT02_08_04', 'RTIRD.TC_TAXES_PRIMES',                  4),
        mk('RT02_08_05', 'RTIRD.TC_TAXES_ACCESSOIRES',             5),
        mk('RT02_08_06', 'RTIRD.TC_TAXES_COMMISSIONS',             6),
        mk('RT02_08_07', 'RTIRD.TC_TIMBRES_DIMENSION',             7),
        mk('RT02_08_08', 'RTIRD.TC_TIMBRES_GRADUES',               8),
        mk('RT02_08_09', 'RTIRD.TC_EXONERATIONS_TIMBRES',          9),
        mk('RT02_08_10', 'RTIRD.TC_COMMISSIONS_PRIMES',            10),
        mk('RT02_08_11', 'RTIRD.TC_COMMISSIONS_ACCESSOIRES',       11),
        mk('RT02_08_12', 'RTIRD.TC_COMMISSIONS_APPORT_PRIMES',     12),
        mk('RT02_08_13', 'RTIRD.TC_COMMISSIONS_APPORT_ACCESS',     13),
        mk('RT02_08_14', 'RTIRD.TC_COMMISSIONS_ENCAISSEMENTS',     14),
        mk('RT02_08_15', 'RTIRD.TC_MODE_ENCAISS_TAXES',            15),
      ]),
      mk('RT02_09', 'RTIRD.REGIONS_VILLES',               9),
      mk('RT02_10', 'RTIRD.COLONNES_ETAT_BORDERAUX',      10),
      mk('RT02_11', 'RTIRD.NATURE_DOCUMENT',              11),
      mk('RT02_12', 'RTIRD.TYPE_DOCUMENT',                12),
      mk('RT02_13', 'RTIRD.TYPE_DOCUMENT_CATEGORIE',      13),
      mk('RT02_14', 'RTIRD.GESTION_STOCK_DOCUMENT',       14),
      mk('RT02_15', 'RTIRD.STOCK_ATTESTATIONS',           15),
      mk('RT02_16', 'RTIRD.CONSULTATION_STOCK_DOCUMENT',  16),
      mk('RT02_17', 'RTIRD.STRUCTURE_IMPORT_RISQUES',     17),
      mk('RT02_18', 'RTIRD.POUVOIR_SOUSCRIPTION',         18),
      mk('RT02_19', 'RTIRD.PARAMETRES_ETATS_PRODUCTION',  19),
    ]),
    mk('RT03', 'RTIRD.SINISTRES', 3, undefined, [
      mk('RT03_01', 'RTIRD.REGISTRES_SINISTRES',              1),
      mk('RT03_02', 'RTIRD.SORTS_SINISTRES',                  2),
      mk('RT03_03', 'RTIRD.TYPES_LIEUX_SINISTRES',            3),
      mk('RT03_04', 'RTIRD.TYPES_TIERS',                      4),
      mk('RT03_05', 'RTIRD.TYPES_TIERS_CATEGORIE',            5),
      mk('RT03_06', 'RTIRD.NATURES_SINISTRES',                6),
      mk('RT03_07', 'RTIRD.NATURES_SINISTRES_CATEGORIE',      7),
      mk('RT03_08', 'RTIRD.CAUSES_SINISTRES',                 8),
      mk('RT03_09', 'RTIRD.CAUSES_SINISTRES_CATEGORIE',       9),
      mk('RT03_10', 'RTIRD.EVENEMENTS_GARANTIS',              10),
      mk('RT03_11', 'RTIRD.EVENEMENTS_GARANTIS_CATEGORIE',    11),
      mk('RT03_12', 'RTIRD.PROVISIONS_MOYENNES_SINISTRES',    12),
      mk('RT03_13', 'RTIRD.CARACTERISTIQUES_SINISTRES',       13),
      mk('RT03_14', 'RTIRD.CARACT_SINISTRES_CAUSES',          14),
      mk('RT03_15', 'RTIRD.MOTIFS_DEPLACEMENT',               15),
      mk('RT03_16', 'RTIRD.EVENEMENTS_SUIVI',                 16),
      mk('RT03_17', 'RTIRD.REGLEMENTS',                       17),
      mk('RT03_18', 'RTIRD.INSTANCES_JUDICIAIRES',            18),
      mk('RT03_19', 'RTIRD.PARAMETRES_ETATS_SINISTRES',       19),
    ]),
    mk('RT04', 'RTIRD.TARIFS', 4, undefined, [
      mk('RT04_01', 'RTIRD.TYPES_TARIFS',                       1),
      mk('RT04_02', 'RTIRD.TYPES_TARIFS_CATEGORIE',             2),
      mk('RT04_03', 'RTIRD.UNITES_CARACTERISTIQUES',            3),
      mk('RT04_04', 'RTIRD.RELATIONS_CARACTERISTIQUES',         4),
      mk('RT04_05', 'RTIRD.RELATIONS_CARACT_SINISTRE',          5),
      mk('RT04_06', 'RTIRD.CONDITIONS_CARACTERISTIQUES',        6),
      mk('RT04_07', 'RTIRD.REDUCTIONS',                         7),
      mk('RT04_08', 'RTIRD.REDUCTION_FLOTTE',                   8),
      mk('RT04_09', 'RTIRD.CARACTERISTIQUES_EDITIONS',          9),
      mk('RT04_10', 'RTIRD.CARACTERISTIQUES_RUBRIQUES_EDITIONS',10),
      mk('RT04_11', 'RTIRD.TARIF_TABLEAU',                      11),
      mk('RT04_12', 'RTIRD.TARIF_PRODUCTION',                   12),
      mk('RT04_13', 'RTIRD.METHODE_CALCUL_SINISTRE',            13),
    ]),
    mk('RT05', 'RTIRD.ENTITES_EXTERNES', 5, undefined, [
      mk('RT05_01', 'RTIRD.TYPES_INTERMEDIAIRES',       1),
      mk('RT05_02', 'RTIRD.INTERMEDIAIRES',             2),
      mk('RT05_03', 'RTIRD.TYPES_APPORTEURS',           3),
      mk('RT05_04', 'RTIRD.APPORTEURS',                 4),
      mk('RT05_05', 'RTIRD.NATURES_AUXILIAIRES',        5),
      mk('RT05_06', 'RTIRD.AUXILIAIRES_BENEFICIAIRES',  6),
      mk('RT05_07', 'RTIRD.BANQUES',                    7),
      mk('RT05_08', 'RTIRD.CAISSES',                    8),
    ]),
  ],
  settings: [
    mk('SET01', 'Paramétrage Général', 1),
    mk('SET02', 'Sécurité',            2),
  ],
};
import { AuthService } from '../../core/auth/auth.service';
import { ProfilType } from '../../shared/enum/ProfilType';

@Component({
  selector: 'app-module-home',
  standalone: true,
  imports: [CommonModule, RouterModule, TranslatePipe],
  template: `
    <div class="mh-root">

      <!-- En-tête module -->
      <div class="mh-header">
        <div class="mh-icon-wrap"><i [class]="icon"></i></div>
        <div>
          <h2 class="mh-title">{{ title }}</h2>
          <p class="mh-subtitle">{{ 'MODULE.SUBTITLE' | translate }}</p>
        </div>
      </div>

      <!-- Chargement menus -->
      <div class="mh-loading" *ngIf="isLoading">
        <i class="fas fa-spinner fa-spin mr-2"></i> {{ 'COMMON.LOADING' | translate }}
      </div>

      <!-- Menus accordéon -->
      <ng-container *ngIf="!isLoading && menus.length > 0">
        <ng-container *ngFor="let menu of menus; let i = index; trackBy: trackByCodeModu">

          <!-- En-tête cliquable -->
          <div class="mh-section-header" (click)="toggleSection(menu.codeModu)"
               [class.mh-section-open]="isSectionOpen(menu.codeModu)">
            <div class="mh-section-left">
              <span class="mh-section-num">{{ i + 1 }}</span>
              <span>{{ safeLabel(menu.label) }}</span>
            </div>
            <div class="mh-section-right">
              <span class="mh-section-count" *ngIf="menu.children && menu.children.length > 0">
                {{ menu.children.length }} items
              </span>
              <i class="fas mh-section-arrow"
                 [class.fa-angle-down]="isSectionOpen(menu.codeModu)"
                 [class.fa-angle-right]="!isSectionOpen(menu.codeModu)"></i>
            </div>
          </div>

          <!-- Niveau 1 ouvert -->
          <ng-container *ngIf="isSectionOpen(menu.codeModu)">

            <!-- Niveau 2 avec sous-enfants → sous-accordéon -->
            <ng-container *ngFor="let child of menu.children; let j = index; trackBy: trackByCodeModu">
              <ng-container *ngIf="child.children && child.children.length > 0">
                <div class="mh-sub-header" (click)="toggleSection(child.codeModu)"
                     [class.mh-sub-open]="isSectionOpen(child.codeModu)">
                  <div class="mh-section-left">
                    <span class="mh-sub-num">{{ j + 1 }}</span>
                    <span>{{ safeLabel(child.label) }}</span>
                  </div>
                  <div class="mh-section-right">
                    <span class="mh-section-count">{{ child.children.length }}</span>
                    <i class="fas mh-section-arrow"
                       [class.fa-angle-down]="isSectionOpen(child.codeModu)"
                       [class.fa-angle-right]="!isSectionOpen(child.codeModu)"></i>
                  </div>
                </div>
                <div class="mh-submenu-grid" *ngIf="isSectionOpen(child.codeModu)">
                  <div class="mh-menu-card mh-menu-clickable"
                       *ngFor="let leaf of child.children; let k = index; trackBy: trackByCodeModu"
                       (click)="navigate(leaf)">
                    <div class="mh-menu-num mh-menu-num-child">{{ k + 1 }}</div>
                    <div class="mh-menu-info"><span class="mh-menu-label">{{ safeLabel(leaf.label) }}</span></div>
                    <i class="fas fa-arrow-right" style="color:#2563a8;font-size:.85rem"></i>
                  </div>
                </div>
              </ng-container>
              <!-- Niveau 2 sans enfants → carte directe -->
              <div class="mh-submenu-grid" *ngIf="!child.children || child.children.length === 0">
                <div class="mh-menu-card mh-menu-clickable" (click)="navigate(child)">
                  <div class="mh-menu-num mh-menu-num-child">{{ j + 1 }}</div>
                  <div class="mh-menu-info"><span class="mh-menu-label">{{ safeLabel(child.label) }}</span></div>
                  <i class="fas fa-arrow-right" style="color:#2563a8;font-size:.85rem"></i>
                </div>
              </div>
            </ng-container>

            <!-- Niveau 1 sans enfants -->
            <div class="mh-submenu-grid" *ngIf="!menu.children || menu.children.length === 0">
              <div class="mh-menu-card mh-menu-clickable" (click)="navigate(menu)">
                <div class="mh-menu-num">{{ i + 1 }}</div>
                <div class="mh-menu-info"><span class="mh-menu-label">{{ safeLabel(menu.label) }}</span></div>
                <i class="fas fa-arrow-right" style="color:#2563a8;font-size:.85rem"></i>
              </div>
            </div>

          </ng-container>

        </ng-container>
      </ng-container>

      <!-- Aucun menu → message En développement -->
      <div class="mh-coming-soon" *ngIf="!isLoading && menus.length === 0">
        <div class="mh-coming-icon"><i class="fas fa-tools"></i></div>
        <h5>{{ 'MODULE.COMING_SOON_TITLE' | translate }}</h5>
        <p>{{ 'MODULE.COMING_SOON_MSG' | translate }}</p>
      </div>

      <!-- Retour accueil -->
      <div class="mh-back">
        <button class="mh-back-btn" (click)="goHome()">
          <i class="fas fa-th-large mr-2"></i>{{ 'MODULE.BACK_HOME' | translate }}
        </button>
      </div>
    </div>
  `,
  styles: [`
    .mh-root { padding: 2rem; max-width: 960px; margin: 0 auto; }

    .mh-header {
      display: flex; align-items: center; gap: 1.5rem;
      background: linear-gradient(135deg, #1e3a5f, #2563a8);
      color: #fff; border-radius: 12px; padding: 1.5rem 2rem;
      margin-bottom: 2rem; box-shadow: 0 4px 20px rgba(0,0,0,.15);
    }
    .mh-icon-wrap {
      width: 64px; height: 64px; border-radius: 16px;
      background: rgba(255,255,255,.15); display: flex;
      align-items: center; justify-content: center; flex-shrink: 0;
    }
    .mh-icon-wrap i { font-size: 1.8rem; color: #fff; }
    .mh-title    { font-size: 1.6rem; font-weight: 700; margin: 0 0 4px; }
    .mh-subtitle { margin: 0; opacity: .8; font-size: .95rem; }

    .mh-loading { text-align: center; padding: 2rem; color: #6c757d; }

    .mh-section-header {
      display: flex; align-items: center; justify-content: space-between;
      background: #1e3a5f; color: #fff;
      border-radius: 8px; padding: .75rem 1rem;
      margin: .5rem 0 0; font-weight: 700; font-size: .95rem;
      cursor: pointer; user-select: none;
      transition: background .18s;
    }
    .mh-section-header:hover { background: #2563a8; }
    .mh-section-open { background: #2563a8 !important; border-radius: 8px 8px 0 0; }
    .mh-section-left { display: flex; align-items: center; gap: .75rem; }
    .mh-section-right { display: flex; align-items: center; gap: .75rem; }
    .mh-section-num {
      width: 28px; height: 28px; border-radius: 6px;
      background: rgba(255,255,255,.2); display: flex;
      align-items: center; justify-content: center;
      font-size: .8rem; font-weight: 700; flex-shrink: 0;
    }
    .mh-section-count { font-size: .78rem; opacity: .75; }
    .mh-section-arrow { font-size: .9rem; transition: transform .2s; }
    .mh-submenu-grid {
      display: grid; grid-template-columns: repeat(auto-fill, minmax(220px,1fr));
      gap: .5rem; padding: .6rem; margin-bottom: .25rem;
      background: #f8f9fa; border: 1px solid #dee2e6;
      border-top: none; border-radius: 0 0 8px 8px;
    }
    .mh-menu-num-child {
      background: linear-gradient(135deg, #2563a8, #3b82f6) !important;
    }
    .mh-sub-header {
      display: flex; align-items: center; justify-content: space-between;
      background: #2c4f7c; color: #fff;
      border-radius: 6px; padding: .55rem .9rem;
      margin: .3rem 0 0 1rem; font-weight: 600; font-size: .88rem;
      cursor: pointer; user-select: none; transition: background .18s;
    }
    .mh-sub-header:hover { background: #3b6ca8; }
    .mh-sub-open { background: #3b6ca8 !important; border-radius: 6px 6px 0 0; }
    .mh-sub-num {
      width: 22px; height: 22px; border-radius: 5px;
      background: rgba(255,255,255,.2); display: flex;
      align-items: center; justify-content: center;
      font-size: .75rem; font-weight: 700; flex-shrink: 0; margin-right: .6rem;
    }
    .mh-submenu-grid { margin-left: 1rem; }

    .mh-menu-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px,1fr)); gap: .65rem; margin-bottom: 1.5rem; }
    .mh-menu-card {
      display: flex; align-items: center; gap: .75rem;
      background: #fff; border: 1px solid #e9ecef;
      border-radius: 10px; padding: .9rem 1rem;
      box-shadow: 0 2px 6px rgba(0,0,0,.05);
    }
    .mh-menu-num {
      width: 36px; height: 36px; border-radius: 8px;
      background: linear-gradient(135deg, #1e3a5f, #2563a8);
      color: #fff; display: flex; align-items: center;
      justify-content: center; font-weight: 700; font-size: .85rem;
      flex-shrink: 0;
    }
    .mh-menu-info { flex: 1; min-width: 0; }
    .mh-menu-label { display: block; font-weight: 600; color: #1e3a5f; font-size: .9rem; }
    .mh-menu-form  { display: block; font-size: .75rem; color: #6c757d; margin-top: 2px; }
    .mh-menu-wip        { color: #adb5bd; font-size: .85rem; flex-shrink: 0; }
    .mh-menu-clickable  { cursor: pointer; border-color: #c8d9f0; }
    .mh-menu-clickable:hover { background: #f0f5ff; border-color: #2563a8; transform: translateX(4px); transition: all .15s; }

    .mh-coming-soon {
      text-align: center; background: #f8f9fa;
      border: 2px dashed #dee2e6; border-radius: 12px;
      padding: 2rem; margin-bottom: 1.5rem; color: #6c757d;
    }
    .mh-coming-icon { font-size: 2rem; margin-bottom: .75rem; color: #adb5bd; }
    .mh-coming-soon h5 { font-weight: 600; color: #495057; margin-bottom: .4rem; }
    .mh-coming-soon p  { margin: 0; font-size: .9rem; }

    .mh-back { display: flex; justify-content: center; }
    .mh-back-btn {
      background: linear-gradient(135deg, #1e3a5f, #2563a8);
      color: #fff; border: none; border-radius: 8px;
      padding: .75rem 2rem; font-weight: 600; cursor: pointer;
      transition: all .2s; box-shadow: 0 2px 8px rgba(37,99,168,.3);
    }
    .mh-back-btn:hover { transform: translateY(-2px); box-shadow: 0 4px 16px rgba(37,99,168,.4); }
  `]
})
export class ModuleHomeComponent implements OnInit, OnDestroy {

  title     = '';
  icon      = '';
  code      = '';
  isLoading = false;
  menus: MenuTreeItem[] = [];
  private openSections = new Set<string>();

  toggleSection(code: string): void {
    if (this.openSections.has(code)) this.openSections.delete(code);
    else this.openSections.add(code);
  }

  isSectionOpen(code: string): boolean {
    return this.openSections.has(code);
  }

  // Certains libellés Oracle (ex: "HISTORIQUE") coïncident avec un espace de noms i18n
  // existant ailleurs dans l'app (ex: fr.json > HISTORIQUE.SUSPENSION_TITLE...) — ngx-translate
  // retourne alors l'objet imbriqué au lieu d'une chaîne, affiché "[object Object]".
  // On revient au libellé brut si la traduction ne renvoie pas une chaîne.
  safeLabel(label: string): string {
    if (!label) return label;
    const t = this.translate.instant(label);
    return typeof t === 'string' ? t : label;
  }

  trackByCodeModu(_index: number, item: MenuTreeItem): string {
    return item.codeModu;
  }

  private readonly destroy$ = new Subject<void>();

  constructor(
    private route:               ActivatedRoute,
    private router:              Router,
    private http:                HttpClient,
    private authService:         AuthService,
    private activeModuleService: ActiveModuleService,
    private translate:           TranslateService
  ) {}

  ngOnInit(): void {
    // Seulement mettre à jour les menus quand activeModule est non-null (évite l'émission null initiale)
    this.activeModuleService.activeModule$.pipe(takeUntil(this.destroy$)).subscribe(mod => {
      if (mod) this.applyMenus(mod.menus ?? []);
    });

    this.route.paramMap.pipe(takeUntil(this.destroy$)).subscribe(params => {
      this.code = params.get('code') ?? '';
      const mod = this.activeModuleService.current;

      // Restaurer le titre/icône depuis la map statique si module perdu après reload
      const meta = MODULE_META[this.code];
      this.title = mod?.title ?? meta?.title ?? this.code;
      this.icon  = mod?.icon  ?? meta?.icon  ?? 'fas fa-cube';

      // Si activeModule est null (reload), le recréer pour que setMenus() fonctionne
      if (!mod) {
        this.activeModuleService.set({ code: this.code, title: this.title, icon: this.icon });
      }

      if (mod?.menus?.length) {
        this.applyMenus(mod.menus);
      } else {
        this.loadMenuTree();
      }
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  private loadMenuTree(): void {
    const session  = this.authService.getSessionForPortal(ProfilType.ESPHERE)
                  ?? this.authService.getSessionForPortal(ProfilType.PAYLOAD);
    const username = session?.userDTO?.username;
    if (!username || !this.code) return;

    this.isLoading = true;

    this.http.get<{ success: boolean; data: MenuTreeItem[] }>(
      `/gateway-proxy/api/esphere-ass-microservice-admin/auth/menu-tree/${username}/${this.code}`
    ).pipe(takeUntil(this.destroy$))
     .subscribe({
       next: res => {
         const menus = res?.data ?? [];
         this.activeModuleService.setMenus(menus);
         this.applyMenus(menus); // appel direct — ne dépend pas de setMenus
         this.isLoading = false;
       },
       error: () => {
         this.applyMenus([]); // fallback statique
         this.isLoading = false;
       }
     });
  }

  private applyMenus(oracle: MenuTreeItem[]): void {
    const sanitize = (items: MenuTreeItem[]): MenuTreeItem[] =>
      items
        .filter(m => typeof m.label === 'string' && m.label.trim() !== '')
        .map(m => ({ ...m, children: sanitize(m.children ?? []) }));

    const clean = sanitize(oracle);
    if (STATIC_OVERRIDE_MODULES.has(this.code)) {
      this.menus = STATIC_MODULE_MENUS[this.code] ?? clean;
      return;
    }
    // "Contenu réel" = plusieurs items, ou un item avec des enfants (ex: accès restreint
    // à une seule option, enrichi d'un enfant réel côté backend). Un seul item sans enfant
    // = réponse Oracle trop pauvre pour ce menu (ex: Administration) → liste statique.
    const hasRealContent = clean.length > 1 || clean.some(m => m.children.length > 0);
    this.menus = hasRealContent ? clean : (STATIC_MODULE_MENUS[this.code] ?? clean);
  }

  navigate(item: MenuTreeItem): void {
    if (item.children && item.children.length > 0) return; // géré par toggleSection
    if (item.formAppl) {
      this.router.navigate([item.formAppl]);
    } else {
      this.router.navigate(['/module', this.code, 'item', item.codeModu]);
    }
  }

  goHome(): void {
    this.activeModuleService.clear();
    this.router.navigate(['/home']);
  }
}
