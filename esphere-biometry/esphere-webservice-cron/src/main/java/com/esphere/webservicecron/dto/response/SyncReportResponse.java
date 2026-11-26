package com.esphere.webservicecron.dto.response;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Rapport d'exécution d'une synchronisation (équivalent du fichier
 * "echec_*.txt" écrit par le PHP legacy, mais retourné en JSON).
 */
@Data
@Builder
public class SyncReportResponse {
    private int nbTraites;
    private int nbEchecs;
    private int nbCreations;
    private int nbMisAJour;
    private int nbDesactives;
    /** Detail des enregistrements traites avec succes (crees ou mis a jour). Limite a MAX_DETAILS lignes. */
    private List<String> lignesTraitees;
    private List<String> lignesEnEchec;
}
