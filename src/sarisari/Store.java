package sarisari;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * The tindahan's "brain": inventory, sales log and utang (credit) ledger.
 * Everything is saved as CSV files inside the data folder.
 */
public class Store {
    public enum Payment { CASH, UTANG }

    /** One line of a sale. */
    public record SaleLine(String code, String name, int qty, long unitPrice) {
        public long subtotal() { return unitPrice * qty; }
    }

    /** One finished sale (a resibo). */
    public record Sale(String receiptNo, LocalDateTime time, List<SaleLine> lines, Payment payment, String customer) {
        public long total() { return lines.stream().mapToLong(SaleLine::subtotal).sum(); }
    }

    static final DateTimeFormatter TS = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final Path dataDir;
    private final Map<String, Product> products = new LinkedHashMap<>();
    private final List<Sale> sales = new ArrayList<>();
    private final Map<String, Long> utang = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    public Store(Path dataDir) { this.dataDir = dataDir; }

    // ------------------------------------------------------------ loading / saving

    public void load() throws IOException {
        Files.createDirectories(dataDir);
        Path inv = dataDir.resolve("inventory.csv");
        if (!Files.exists(inv)) seedDefaults();
        else {
            for (String line : readData(inv)) {
                Product p = Product.fromCsv(line);
                products.put(p.getCode(), p);
            }
        }
        for (String line : readData(dataDir.resolve("sales.csv"))) sales.add(saleFromCsv(line));
        for (String line : readData(dataDir.resolve("utang.csv"))) {
            String[] f = Csv.split(line);
            utang.put(f[0], Long.parseLong(f[1].trim()));
        }
    }

    public void save() throws IOException {
        Files.createDirectories(dataDir);
        List<String> inv = new ArrayList<>();
        inv.add("code,name,category,price_centavos,stock,reorder_level");
        products.values().forEach(p -> inv.add(p.toCsv()));
        Files.write(dataDir.resolve("inventory.csv"), inv, StandardCharsets.UTF_8);

        List<String> s = new ArrayList<>();
        s.add("receipt,time,payment,customer,items");
        sales.forEach(sale -> s.add(saleToCsv(sale)));
        Files.write(dataDir.resolve("sales.csv"), s, StandardCharsets.UTF_8);

        List<String> u = new ArrayList<>();
        u.add("customer,balance_centavos");
        utang.forEach((k, v) -> u.add(Csv.escape(k) + "," + v));
        Files.write(dataDir.resolve("utang.csv"), u, StandardCharsets.UTF_8);
    }

    private static List<String> readData(Path file) throws IOException {
        if (!Files.exists(file)) return List.of();
        return Files.readAllLines(file, StandardCharsets.UTF_8).stream()
                .skip(1).filter(l -> !l.isBlank()).collect(Collectors.toList());
    }

    private void seedDefaults() {
        addProduct(new Product("C01", "Kape 3-in-1 sachet", "Ilimnon", 1000, 60, 15));
        addProduct(new Product("C02", "Softdrinks 290ml", "Ilimnon", 2000, 24, 6));
        addProduct(new Product("C03", "Mineral water 500ml", "Ilimnon", 1500, 30, 8));
        addProduct(new Product("P01", "Pancit canton", "Pagkaon", 1800, 40, 10));
        addProduct(new Product("P02", "Sardinas 155g", "Pagkaon", 2600, 20, 5));
        addProduct(new Product("P03", "Pandesal (5 pcs)", "Pagkaon", 2500, 15, 5));
        addProduct(new Product("P04", "Bugas 1 kilo", "Pagkaon", 5200, 25, 5));
        addProduct(new Product("P05", "Itlog (1 pc)", "Pagkaon", 900, 30, 12));
        addProduct(new Product("S01", "Sabon panlaba", "Gamit sa balay", 1200, 18, 5));
        addProduct(new Product("S02", "Shampoo sachet", "Gamit sa balay", 800, 48, 12));
        addProduct(new Product("S03", "Kandila", "Gamit sa balay", 600, 4, 5));
        addProduct(new Product("L01", "Load card 50", "Load", 5000, 10, 3));
    }

    private static String saleToCsv(Sale s) {
        String items = s.lines().stream()
                .map(l -> l.code() + ":" + l.qty() + ":" + l.unitPrice() + ":" + l.name().replace("|", "/").replace(":", " "))
                .collect(Collectors.joining("|"));
        return String.join(",", s.receiptNo(), s.time().format(TS), s.payment().name(),
                Csv.escape(s.customer() == null ? "" : s.customer()), Csv.escape(items));
    }

    private static Sale saleFromCsv(String line) {
        String[] f = Csv.split(line);
        List<SaleLine> lines = new ArrayList<>();
        for (String part : f[4].split("\\|")) {
            String[] x = part.split(":", 4);
            lines.add(new SaleLine(x[0], x[3], Integer.parseInt(x[1]), Long.parseLong(x[2])));
        }
        return new Sale(f[0], LocalDateTime.parse(f[1], TS), lines, Payment.valueOf(f[2]),
                f[3].isBlank() ? null : f[3]);
    }

    // ------------------------------------------------------------ inventory

    public void addProduct(Product p) {
        if (products.containsKey(p.getCode())) throw new IllegalArgumentException("Naa nay code nga " + p.getCode());
        products.put(p.getCode(), p);
    }

    public Optional<Product> find(String code) {
        return Optional.ofNullable(products.get(code.trim().toUpperCase()));
    }

    public Collection<Product> products() { return Collections.unmodifiableCollection(products.values()); }

    public List<Product> lowStock() {
        return products.values().stream().filter(Product::isLowStock)
                .sorted(Comparator.comparingInt(Product::getStock)).toList();
    }

    public List<Product> search(String text) {
        String q = text.toLowerCase();
        return products.values().stream()
                .filter(p -> p.getName().toLowerCase().contains(q) || p.getCode().toLowerCase().contains(q)
                        || p.getCategory().toLowerCase().contains(q))
                .toList();
    }

    // ------------------------------------------------------------ selling

    /**
     * Completes a sale: checks stock for every line first, then deducts it,
     * logs the sale and (for UTANG) adds the total to the customer's balance.
     */
    public Sale checkout(Map<String, Integer> cart, Payment payment, String customer, LocalDateTime when) {
        if (cart.isEmpty()) throw new IllegalStateException("Walay sulod ang cart");
        if (payment == Payment.UTANG && (customer == null || customer.isBlank()))
            throw new IllegalArgumentException("Kinahanglan ang ngalan sa suki para sa utang");
        List<SaleLine> lines = new ArrayList<>();
        for (var e : cart.entrySet()) {
            Product p = find(e.getKey()).orElseThrow(() -> new IllegalArgumentException("Walay produkto: " + e.getKey()));
            if (e.getValue() > p.getStock())
                throw new IllegalStateException("Kulang ang stock sa " + p.getName() + " (" + p.getStock() + " na lang)");
            lines.add(new SaleLine(p.getCode(), p.getName(), e.getValue(), p.getPriceCentavos()));
        }
        for (SaleLine l : lines) products.get(l.code()).removeStock(l.qty());
        String receipt = String.format("R%s-%04d", when.format(DateTimeFormatter.ofPattern("yyMMdd")), sales.size() + 1);
        Sale sale = new Sale(receipt, when, List.copyOf(lines), payment, payment == Payment.UTANG ? customer.trim() : null);
        sales.add(sale);
        if (payment == Payment.UTANG) utang.merge(customer.trim(), sale.total(), Long::sum);
        return sale;
    }

    public long cartTotal(Map<String, Integer> cart) {
        long t = 0;
        for (var e : cart.entrySet()) t += find(e.getKey()).map(Product::getPriceCentavos).orElse(0L) * e.getValue();
        return t;
    }

    // ------------------------------------------------------------ utang

    public Map<String, Long> utangBalances() { return Collections.unmodifiableMap(utang); }

    public long payUtang(String customer, long amount) {
        Long bal = utang.get(customer);
        if (bal == null) throw new IllegalArgumentException("Walay utang si " + customer);
        if (amount <= 0) throw new IllegalArgumentException("Amount must be positive");
        if (amount > bal) throw new IllegalArgumentException("Sobra ang bayad. Utang: " + Money.fmt(bal));
        long left = bal - amount;
        if (left == 0) utang.remove(customer); else utang.put(customer, left);
        return left;
    }

    // ------------------------------------------------------------ reports

    public record DailyReport(LocalDate date, int transactions, long cash, long credit, List<Map.Entry<String, Integer>> topItems) {
        public long total() { return cash + credit; }
    }

    public DailyReport report(LocalDate date) {
        List<Sale> today = sales.stream().filter(s -> s.time().toLocalDate().equals(date)).toList();
        long cash = today.stream().filter(s -> s.payment() == Payment.CASH).mapToLong(Sale::total).sum();
        long credit = today.stream().filter(s -> s.payment() == Payment.UTANG).mapToLong(Sale::total).sum();
        Map<String, Integer> qty = new HashMap<>();
        today.forEach(s -> s.lines().forEach(l -> qty.merge(l.name(), l.qty(), Integer::sum)));
        List<Map.Entry<String, Integer>> top = qty.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(5).toList();
        return new DailyReport(date, today.size(), cash, credit, top);
    }

    public long inventoryValue() {
        return products.values().stream().mapToLong(p -> p.getPriceCentavos() * p.getStock()).sum();
    }
}
