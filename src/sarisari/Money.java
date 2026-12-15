package sarisari;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Peso helpers. All amounts inside the app are centavos. */
public final class Money {
    private Money() {}

    public static String fmt(long centavos) {
        return String.format("PHP %,.2f", centavos / 100.0);
    }

    /** Parses "12", "12.5", "12.50" or "1,250.00" into centavos. */
    public static long parse(String text) {
        String clean = text.trim().replace(",", "").replace("PHP", "").replace("P", "").trim();
        BigDecimal bd = new BigDecimal(clean).setScale(2, RoundingMode.HALF_UP);
        if (bd.signum() < 0) throw new NumberFormatException("Negative amount");
        return bd.movePointRight(2).longValueExact();
    }
}
