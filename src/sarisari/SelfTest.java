package sarisari;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/** Quick self-check without any test library. Run: java -cp out sarisari.SelfTest */
public class SelfTest {
    private static int passed = 0;

    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("sarisari-test");
        Store s = new Store(tmp);
        s.load(); // seeds default products

        check(Money.parse("12.5") == 1250, "parse 12.5");
        check(Money.parse("1,250") == 125000, "parse 1,250");
        check(Money.fmt(123456).equals("PHP 1,234.56"), "format money");

        Map<String, Integer> cart = new LinkedHashMap<>();
        cart.put("P01", 3);   // 3 x 18.00
        cart.put("C01", 2);   // 2 x 10.00
        check(s.cartTotal(cart) == 7400, "cart total 74.00");
        var sale = s.checkout(cart, Store.Payment.CASH, null, LocalDateTime.of(2026, 12, 14, 9, 0));
        check(sale.total() == 7400, "sale total");
        check(s.find("P01").orElseThrow().getStock() == 37, "stock deducted");

        Map<String, Integer> cart2 = Map.of("P04", 2);
        s.checkout(cart2, Store.Payment.UTANG, "Inday Bebing", LocalDateTime.of(2026, 12, 14, 10, 0));
        check(s.utangBalances().get("Inday Bebing") == 10400, "utang recorded");
        check(s.payUtang("Inday Bebing", 4000) == 6400, "partial payment");

        boolean threw = false;
        try { s.checkout(Map.of("S03", 99), Store.Payment.CASH, null, LocalDateTime.now()); }
        catch (IllegalStateException e) { threw = true; }
        check(threw, "cannot oversell");
        check(s.find("S03").orElseThrow().getStock() == 4, "failed sale leaves stock alone");
        check(s.lowStock().stream().anyMatch(p -> p.getCode().equals("S03")), "low stock alert");

        var r = s.report(java.time.LocalDate.of(2026, 12, 14));
        check(r.transactions() == 2 && r.cash() == 7400 && r.credit() == 10400, "daily report");
        check(r.topItems().get(0).getKey().equals("Pancit canton"), "top item");

        s.save();
        Store again = new Store(tmp);
        again.load();
        check(again.find("P01").orElseThrow().getStock() == 37, "reload inventory");
        check(again.utangBalances().get("Inday Bebing") == 6400, "reload utang");
        check(again.report(java.time.LocalDate.of(2026, 12, 14)).total() == 17800, "reload sales");

        System.out.println("All " + passed + " checks passed.");
    }

    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError("FAILED: " + name);
        passed++;
        System.out.println("  ok - " + name);
    }
}
