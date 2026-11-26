package com.esphere.webservicecron.service;

import java.util.Map;

/** Correspondances historiques de l'import ORASS ; aucun rapprochement par libellé. */
public final class CorrespondanceTypesPrestation {
    private CorrespondanceTypesPrestation() {}
    private static final Map<String, String> CODES = Map.of(
            "CG", "CS0", "CGJ", "CS0", "CGN", "CS0",
            "CS", "CS1", "CSJ", "CS1", "CSN", "CS1",
            "CP", "CS2", "CPJ", "CS2", "CPN", "CS2", "ME01", "PH02");
    public static String codeImport(String code) { return CODES.getOrDefault(code, code); }
    public static String codeComparaison(String code) {
        return code == null ? "" : codeImport(code.trim());
    }
}
