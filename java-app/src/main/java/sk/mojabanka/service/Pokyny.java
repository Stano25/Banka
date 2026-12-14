package sk.mojabanka.service;

import java.security.SecureRandom;
import java.util.HexFormat;

/** Jednorazový token pokynu (32 hex znakov) - ochrana pred dvojitým odoslaním, ako vo webe. */
public final class Pokyny {
    private static final SecureRandom RNG = new SecureRandom();

    private Pokyny() { }

    public static String novy() {
        byte[] b = new byte[16];
        RNG.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }
}
