package sarisari;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Tindahan ni Manang Lorna - Sari-Sari POS
 * Console point-of-sale + inventory + utang ledger for a neighborhood store.
 */
public class Main {
    private static final String LINE = "-".repeat(58);
    private final Scanner in = new Scanner(System.in);
    private final Store store;

    public Main(Store store) { this.store = store; }

    public static void main(String[] args) throws IOException {
        Path data = Path.of(args.length > 0 ? args[0] : "data");
        Store store = new Store(data);
        store.load();
        new Main(store).run();
    }

    private void run() throws IOException {
        banner();
        while (true) {
            System.out.println();
            System.out.println("  [1] Tan-awa ang paninda (inventory)");
            System.out.println("  [2] Baligya (new sale)");
            System.out.println("  [3] Pangita ug produkto (search)");
            System.out.println("  [4] Restock");
            System.out.println("  [5] Dugang bag-ong produkto (add product)");
            System.out.println("  [6] Usba ang presyo (change price)");
            System.out.println("  [7] Low-stock alert");
            System.out.println("  [8] Listahan sa utang (credit ledger)");
            System.out.println("  [9] Report karong adlawa (daily report)");
            System.out.println("  [0] Save ug gawas (save & exit)");
            String choice = ask("Pili");
            if (choice == null) { store.save(); System.out.println("\nNa-save. Salamat!"); return; }
            try {
                switch (choice) {
                    case "1" -> showInventory(store.products());
                    case "2" -> newSale();
                    case "3" -> showInventory(store.search(askNonNull("Unsa imong pangitaon")));
                    case "4" -> restock();
                    case "5" -> addProduct();
                    case "6" -> changePrice();
                    case "7" -> lowStock();
                    case "8" -> utangMenu();
                    case "9" -> report();
                    case "0" -> { store.save(); System.out.println("Na-save ang tanan. Salamat, balik napud!"); return; }
                    default -> System.out.println("  ! Wala sa pilianan.");
                }
                store.save();
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println("  ! " + e.getMessage());
            } catch (InputEnded e) {
                store.save();
                System.out.println("\nNa-save. Salamat!");
                return;
            }
        }
    }

    private void banner() {
        System.out.println("==========================================================");
        System.out.println("   TINDAHAN NI MANANG LORNA  -  Sari-Sari POS");
        System.out.println("   Brgy. Carmen, Cagayan de Oro  |  \"Suki ka namo!\"");
        System.out.println("==========================================================");
        int low = store.lowStock().size();
        if (low > 0) System.out.println("  (!) " + low + " ka produkto ang hapit na mahutdan. Pilia ang [7].");
    }

    // ------------------------------------------------------------ screens

    private void showInventory(Collection<Product> list) {
        if (list.isEmpty()) { System.out.println("  Walay nakit-an."); return; }
        System.out.println(LINE);
        System.out.printf("  %-5s %-22s %-14s %12s %5s%n", "CODE", "PRODUKTO", "KATEGORYA", "PRESYO", "STOCK");
        System.out.println(LINE);
        for (Product p : list) {
            System.out.printf("  %-5s %-22s %-14s %12s %5d%s%n", p.getCode(), cut(p.getName(), 22),
                    cut(p.getCategory(), 14), Money.fmt(p.getPriceCentavos()), p.getStock(), p.isLowStock() ? " !" : "");
        }
        System.out.println(LINE);
        System.out.println("  Total value sa paninda: " + Money.fmt(store.inventoryValue()));
    }

    private void newSale() {
        Map<String, Integer> cart = new LinkedHashMap<>();
        System.out.println("  I-type ang CODE ug QTY (e.g. P01 2). Blank = checkout, X = cancel.");
        while (true) {
            String line = askNonNull("  Item");
            if (line.isBlank()) break;
            if (line.equalsIgnoreCase("x")) { System.out.println("  Gi-cancel ang baligya."); return; }
            String[] parts = line.trim().split("\\s+");
            Optional<Product> p = store.find(parts[0]);
            if (p.isEmpty()) { System.out.println("  ! Walay produkto nga " + parts[0]); continue; }
            int qty;
            try { qty = parts.length > 1 ? Integer.parseInt(parts[1]) : 1; }
            catch (NumberFormatException e) { System.out.println("  ! Sayop nga qty"); continue; }
            if (qty <= 0) { System.out.println("  ! Qty must be 1 or more"); continue; }
            int already = cart.getOrDefault(p.get().getCode(), 0);
            if (already + qty > p.get().getStock()) {
                System.out.println("  ! " + p.get().getStock() + " na lang ang stock sa " + p.get().getName());
                continue;
            }
            cart.merge(p.get().getCode(), qty, Integer::sum);
            System.out.printf("    + %d x %s  -> Subtotal: %s%n", qty, p.get().getName(), Money.fmt(store.cartTotal(cart)));
        }
        if (cart.isEmpty()) { System.out.println("  Walay sulod ang cart."); return; }

        long total = store.cartTotal(cart);
        System.out.println("  TOTAL: " + Money.fmt(total));
        String pay = askNonNull("  Bayad: [C] Cash  [U] Utang").trim().toUpperCase();
        Store.Sale sale;
        long cash = 0;
        if (pay.startsWith("U")) {
            String name = askNonNull("  Ngalan sa suki");
            sale = store.checkout(cart, Store.Payment.UTANG, name, LocalDateTime.now().withNano(0));
        } else {
            while (true) {
                try {
                    cash = Money.parse(askNonNull("  Kwarta nga gihatag"));
                    if (cash < total) { System.out.println("  ! Kulang ang kwarta."); continue; }
                    break;
                } catch (NumberFormatException | ArithmeticException e) {
                    System.out.println("  ! Sayop nga amount.");
                }
            }
            sale = store.checkout(cart, Store.Payment.CASH, null, LocalDateTime.now().withNano(0));
        }
        printReceipt(sale, cash);
    }

    private void printReceipt(Store.Sale sale, long cash) {
        System.out.println();
        System.out.println("  ********* TINDAHAN NI MANANG LORNA *********");
        System.out.println("  Resibo: " + sale.receiptNo() + "   " + sale.time().format(DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a")));
        System.out.println("  " + "-".repeat(44));
        for (Store.SaleLine l : sale.lines()) {
            System.out.printf("  %-24s x%-3d %14s%n", cut(l.name(), 24), l.qty(), Money.fmt(l.subtotal()));
        }
        System.out.println("  " + "-".repeat(44));
        System.out.printf("  %-28s %14s%n", "TOTAL", Money.fmt(sale.total()));
        if (sale.payment() == Store.Payment.CASH) {
            System.out.printf("  %-28s %14s%n", "Cash", Money.fmt(cash));
            System.out.printf("  %-28s %14s%n", "Sukli (change)", Money.fmt(cash - sale.total()));
        } else {
            System.out.printf("  %-28s %14s%n", "UTANG ni " + sale.customer(),
                    Money.fmt(store.utangBalances().getOrDefault(sale.customer(), 0L)));
        }
        System.out.println("  ********  Salamat, suki! Balik-balik! ********");
    }

    private void restock() {
        Product p = askProduct();
        int qty = askInt("  Pila ka buok idugang");
        p.addStock(qty);
        System.out.println("  OK! " + p.getName() + " stock karon: " + p.getStock());
    }

    private void addProduct() {
        String code = askNonNull("  Code (e.g. P06)");
        String name = askNonNull("  Ngalan");
        String cat = askNonNull("  Kategorya");
        long price = askMoney("  Presyo");
        int stock = askInt("  Stock");
        int reorder = askInt("  Reorder level (alert kung ubos na)");
        store.addProduct(new Product(code, name, cat, price, stock, reorder));
        System.out.println("  Na-add ang " + name + "!");
    }

    private void changePrice() {
        Product p = askProduct();
        System.out.println("  Karon: " + Money.fmt(p.getPriceCentavos()));
        p.setPriceCentavos(askMoney("  Bag-ong presyo"));
        System.out.println("  Na-update: " + p.getName() + " = " + Money.fmt(p.getPriceCentavos()));
    }

    private void lowStock() {
        List<Product> low = store.lowStock();
        if (low.isEmpty()) { System.out.println("  Okay ra tanan, walay hapit mahutdan. :)"); return; }
        System.out.println("  HAPIT NA MAHUTDAN - i-restock dayon:");
        for (Product p : low) {
            int suggest = Math.max(p.getReorderLevel() * 3 - p.getStock(), 1);
            System.out.printf("   - %-5s %-22s stock %3d  (suggest order: %d)%n", p.getCode(), cut(p.getName(), 22), p.getStock(), suggest);
        }
    }

    private void utangMenu() {
        Map<String, Long> bal = store.utangBalances();
        if (bal.isEmpty()) { System.out.println("  Walay utang. Nindot!"); return; }
        long sum = 0;
        System.out.println("  LISTAHAN SA UTANG");
        for (var e : bal.entrySet()) {
            System.out.printf("   - %-24s %14s%n", e.getKey(), Money.fmt(e.getValue()));
            sum += e.getValue();
        }
        System.out.printf("   %-26s %14s%n", "TOTAL", Money.fmt(sum));
        String who = askNonNull("  Kinsa ang mobayad? (blank = balik)");
        if (who.isBlank()) return;
        long left = store.payUtang(who.trim(), askMoney("  Pila ang ibayad"));
        System.out.println(left == 0 ? "  Bayad na tanan! Salamat." : "  Nabilin nga utang: " + Money.fmt(left));
    }

    private void report() {
        Store.DailyReport r = store.report(LocalDate.now());
        System.out.println("  REPORT - " + r.date().format(DateTimeFormatter.ofPattern("MMMM d, yyyy")));
        System.out.println("  Transactions : " + r.transactions());
        System.out.println("  Cash sales   : " + Money.fmt(r.cash()));
        System.out.println("  Utang sales  : " + Money.fmt(r.credit()));
        System.out.println("  TOTAL SALES  : " + Money.fmt(r.total()));
        if (!r.topItems().isEmpty()) {
            System.out.println("  Top items:");
            int i = 1;
            for (var e : r.topItems()) System.out.printf("   %d. %-24s %d pcs%n", i++, e.getKey(), e.getValue());
        }
    }

    // ------------------------------------------------------------ input helpers

    private static class InputEnded extends RuntimeException {}

    private String ask(String prompt) {
        System.out.print(prompt + ": ");
        if (!in.hasNextLine()) return null;
        return in.nextLine().trim();
    }

    private String askNonNull(String prompt) {
        String s = ask(prompt);
        if (s == null) throw new InputEnded();
        return s;
    }

    private int askInt(String prompt) {
        while (true) {
            try {
                int v = Integer.parseInt(askNonNull(prompt));
                if (v < 0) throw new NumberFormatException();
                return v;
            } catch (NumberFormatException e) { System.out.println("  ! Number lang palihug."); }
        }
    }

    private long askMoney(String prompt) {
        while (true) {
            try { return Money.parse(askNonNull(prompt)); }
            catch (NumberFormatException | ArithmeticException e) { System.out.println("  ! Sayop nga presyo."); }
        }
    }

    private Product askProduct() {
        String code = askNonNull("  Code sa produkto");
        return store.find(code).orElseThrow(() -> new IllegalArgumentException("Walay produkto nga " + code));
    }

    private static String cut(String s, int n) { return s.length() <= n ? s : s.substring(0, n - 1) + "."; }
}
