package sk.mojabanka.model;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Formát zhodný s werkzeug.security vo Flask aplikácii. */
public final class Hesla {
    private static final String PREFIX = "pbkdf2:sha256:1000000$";
    private static final SecureRandom RANDOM = new SecureRandom();

    private Hesla() {}

    public static String hash(String heslo) {
        byte[] sol = new byte[16];
        RANDOM.nextBytes(sol);
        return vypocitaj(heslo, HexFormat.of().formatHex(sol));
    }

    private static String vypocitaj(String heslo, String sol) {
        PBEKeySpec spec = new PBEKeySpec(heslo.toCharArray(), sol.getBytes(StandardCharsets.UTF_8), 1000000, 256);
        try {
            byte[] hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return PREFIX + sol + "$" + HexFormat.of().formatHex(hash);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        } finally {
            spec.clearPassword();
        }
    }

    public static boolean jeHash(String ulozene) {
        return ulozene.startsWith(PREFIX);
    }

    public static boolean over(String heslo, String ulozene) {
        String kandidat = heslo;
        if (jeHash(ulozene)) {
            int koniecSoli = ulozene.indexOf('$', PREFIX.length());
            if (koniecSoli <= PREFIX.length()) return false;
            kandidat = vypocitaj(heslo, ulozene.substring(PREFIX.length(), koniecSoli));
        }
        return MessageDigest.isEqual(kandidat.getBytes(StandardCharsets.UTF_8), ulozene.getBytes(StandardCharsets.UTF_8));
    }
}
