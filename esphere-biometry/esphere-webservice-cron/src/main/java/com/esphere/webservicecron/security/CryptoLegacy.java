package com.esphere.webservicecron.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Reproduction exacte de l'algorithme ESPHERE.
 * Étape 1 : MD5("RS_" + password + "-er")
 * Étape 2 : SHA1(résultat MD5)
 */
public final class CryptoLegacy {

    private CryptoLegacy() {}

    public static String cryptoMD5(String wordToHash) {
        StringBuilder hexString = new StringBuilder();
        try {
            byte[] hash = MessageDigest.getInstance("MD5")
                    .digest(wordToHash.getBytes(StandardCharsets.UTF_8));
            for (byte b : hash) {
                String hex = Integer.toHexString(b);
                if (hex.length() == 1) {
                    hexString.append('0');
                    hexString.append(hex.charAt(hex.length() - 1));
                } else {
                    hexString.append(hex, hex.length() - 2, hex.length());
                }
            }
            return hexString.toString();
        } catch (Exception ex) {
            throw new RuntimeException("Erreur MD5", ex);
        }
    }

    public static String sha1(String base) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            md.update(base.getBytes(StandardCharsets.UTF_8));
            byte[] digest = md.digest();
            StringBuilder hexString = new StringBuilder();
            for (byte b : digest) {
                hexString.append(String.format("%02x", b));
            }
            return hexString.toString();
        } catch (Exception ex) {
            throw new RuntimeException("Erreur SHA-1", ex);
        }
    }

    public static String loginBiometrie(String password) {
        return sha1(cryptoMD5("RS_" + password + "-er"));
    }

    public static boolean matches(String rawPassword, String hashedPassword) {
        if (rawPassword == null || hashedPassword == null) return false;
        return loginBiometrie(rawPassword).equals(hashedPassword);
    }
}
