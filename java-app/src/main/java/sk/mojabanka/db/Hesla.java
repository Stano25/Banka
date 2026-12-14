package sk.mojabanka.db;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Hashovanie hesiel kompatibilné s Werkzeug (Python web):
 * "pbkdf2:sha256:1000000$sol$hex". Hash vytvorený Javou overí Python a naopak.
 */
public final class Hesla {
    public static final String METODA = "pbkdf2:sha256:1000000";
    private static final int ITERACIE = 1_000_000;
    private static final String ABECEDA = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final SecureRandom RNG = new SecureRandom();

    private Hesla() { }

    public static boolean jeHash(String ulozene) {
        return ulozene != null && ulozene.startsWith(METODA + "$");
    }

    public static String zahesluj(String heslo) {
        StringBuilder sol = new StringBuilder();
        for (int i = 0; i < 16; i++) sol.append(ABECEDA.charAt(RNG.nextInt(ABECEDA.length())));
        return METODA + "$" + sol + "$" + pbkdf2(heslo, sol.toString(), ITERACIE);
    }

    /** Overí heslo voči hashu v databáze. */
    public static boolean over(String hash, String heslo) {
        try {
            String[] casti = hash.split("\\$", 3);
            String[] metoda = casti[0].split(":");
            if (casti.length != 3 || metoda.length != 3 || !metoda[0].equals("pbkdf2") || !metoda[1].equals("sha256")) {
                return false;
            }
            String ocakavany = pbkdf2(heslo, casti[1], Integer.parseInt(metoda[2]));
            return MessageDigest.isEqual(ocakavany.getBytes(StandardCharsets.UTF_8),
                    casti[2].getBytes(StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Porovnanie v konštantnom čase pre staršie účty s heslom uloženým ako čistý text. */
    public static boolean rovnake(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private static String pbkdf2(String heslo, String sol, int iteracie) {
        try {
            PBEKeySpec spec = new PBEKeySpec(heslo.toCharArray(), sol.getBytes(StandardCharsets.UTF_8), iteracie, 256);
            byte[] kluc = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return HexFormat.of().formatHex(kluc);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
