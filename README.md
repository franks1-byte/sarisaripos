# 🏪 SariSariPOS — Tindahan ni Manang Lorna

A **Java console point-of-sale (POS) and inventory system** for a neighborhood sari-sari store in Cagayan de Oro.
It handles the real things a tindera does every day: selling, giving change, listing *utang* (credit) of suki,
restocking, and seeing how much was sold today.

> Fictional store for a portfolio project. UI is in Bisaya + English.

## Features

- 📦 **Inventory** — code, name, category, price, stock, reorder level, total stock value
- 🛒 **Baligya (sale)** — add items by code + qty, stock check, cash with *sukli* (change), printed receipt
- 📒 **Utang ledger** — sell on credit to a named suki, see balances, accept partial payments
- ⚠️ **Low-stock alert** — shows items at or below reorder level with a suggested order quantity
- 🔎 **Search** by name, code or category
- 💲 **Change price**, **restock**, **add new product**
- 📊 **Daily report** — transactions, cash vs. utang sales, top 5 items
- 💾 **Saves automatically** to CSV files in `data/` (inventory, sales, utang)
- Money is stored in **centavos** (`long`) so totals never have rounding errors

## How to run

### IntelliJ IDEA
1. **File → Open** and pick the `SariSariPOS` folder.
2. Set the Project SDK to **Java 17 or newer** (File → Project Structure).
3. Open `src/sarisari/Main.java` and click ▶ Run.

### Command line
```bash
javac -d out src/sarisari/*.java
java -cp out sarisari.Main
```

The first run creates `data/` with 12 sample products (kape, pancit canton, bugas, load, etc.).

### Self-test
```bash
java -cp out sarisari.SelfTest
```
Runs 16 checks (money parsing, checkout, stock deduction, overselling, utang, report, save/reload).

## Sample receipt

```
  ********* TINDAHAN NI MANANG LORNA *********
  Resibo: R261214-0001   Dec 14, 2026 4:02 PM
  --------------------------------------------
  Pancit canton            x2        PHP 36.00
  Softdrinks 290ml         x1        PHP 20.00
  --------------------------------------------
  TOTAL                             PHP 56.00
  Cash                             PHP 100.00
  Sukli (change)                    PHP 44.00
  ********  Salamat, suki! Balik-balik! ********
```

## Project structure

```
src/sarisari/
  Main.java      – console menu and screens
  Store.java     – inventory, checkout, utang ledger, reports, CSV saving
  Product.java   – one product
  Money.java     – peso formatting / parsing (centavos)
  Csv.java       – small CSV helper
  SelfTest.java  – checks without a test library
```

## Tech
Java 17+ (records, switch expressions), no external libraries.

---
Made by **John Francis** — BS Computer Engineering, Liceo de Cagayan University
