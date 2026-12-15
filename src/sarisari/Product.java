package sarisari;

/**
 * One item sold in the tindahan. Prices are stored in centavos (long)
 * so the totals never get rounding errors.
 */
public class Product {
    private final String code;
    private String name;
    private String category;
    private long priceCentavos;
    private int stock;
    private int reorderLevel;

    public Product(String code, String name, String category, long priceCentavos, int stock, int reorderLevel) {
        if (code == null || code.isBlank()) throw new IllegalArgumentException("Code is required");
        if (priceCentavos < 0) throw new IllegalArgumentException("Price cannot be negative");
        if (stock < 0) throw new IllegalArgumentException("Stock cannot be negative");
        this.code = code.trim().toUpperCase();
        this.name = name.trim();
        this.category = category.trim();
        this.priceCentavos = priceCentavos;
        this.stock = stock;
        this.reorderLevel = Math.max(0, reorderLevel);
    }

    public String getCode() { return code; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public long getPriceCentavos() { return priceCentavos; }
    public int getStock() { return stock; }
    public int getReorderLevel() { return reorderLevel; }

    public void setPriceCentavos(long priceCentavos) {
        if (priceCentavos < 0) throw new IllegalArgumentException("Price cannot be negative");
        this.priceCentavos = priceCentavos;
    }

    public boolean isLowStock() { return stock <= reorderLevel; }

    public void addStock(int qty) {
        if (qty <= 0) throw new IllegalArgumentException("Quantity must be positive");
        stock += qty;
    }

    public void removeStock(int qty) {
        if (qty <= 0) throw new IllegalArgumentException("Quantity must be positive");
        if (qty > stock) throw new IllegalStateException("Kulang ang stock sa " + name + " (" + stock + " na lang)");
        stock -= qty;
    }

    String toCsv() {
        return String.join(",", code, Csv.escape(name), Csv.escape(category),
                Long.toString(priceCentavos), Integer.toString(stock), Integer.toString(reorderLevel));
    }

    static Product fromCsv(String line) {
        String[] f = Csv.split(line);
        if (f.length < 6) throw new IllegalArgumentException("Bad product line: " + line);
        return new Product(f[0], f[1], f[2], Long.parseLong(f[3].trim()),
                Integer.parseInt(f[4].trim()), Integer.parseInt(f[5].trim()));
    }
}
