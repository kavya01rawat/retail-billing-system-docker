package practical;

import java.util.Scanner;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;

class product {
    int id;
    String name;
    double price;
    int stock;

    product(int id, String name, double price, int stock) {
        this.id = id;
        this.name = name;
        this.price = price;
        this.stock = stock;
    }

    static product[] loadProducts() {

        ArrayList<product> list = new ArrayList<>();

        String query = "SELECT id, name, price, stock FROM products ORDER BY id";

        try (Connection con = DBConnection.getConnection()) {

            if (con == null) {
                return new product[0];
            }

            PreparedStatement ps = con.prepareStatement(query);
            ResultSet rs = ps.executeQuery();

            while (rs.next()) {

                int id = rs.getInt("id");
                String name = rs.getString("name");
                double price = rs.getDouble("price");
                int stock = rs.getInt("stock");

                product p = new product(id, name, price, stock);

                list.add(p);
            }

            rs.close();
            ps.close();

        } catch (SQLException e) {
            System.out.println("Error loading products: " + e.getMessage());
        }

        return list.toArray(new product[0]);
    }

    void stockdisplay() {
        System.out.println("Product ID: " + id);
        System.out.println("Product Name: " + name);
        System.out.println("Product Price: " + price);
        System.out.println("Product Stock: " + stock);
    }

    boolean checkStock(int quantity) {
        if (quantity > 0 && quantity <= stock) {
            return true;
        }
        return false;
    }
}

class cart {

    product[] products = new product[3];
    int[] productQuantities = new int[3];

    int count = 0;

    // Add product
    boolean add(product p, int quantity) {

        if (!p.checkStock(quantity)) {
            System.out.println("Invalid quantity or insufficient stock");
            return false;
        }

        for (int i = 0; i < count; i++) {

            if (products[i].id == p.id) {

                if (productQuantities[i] + quantity > p.stock) {
                    System.out.println("Insufficient stock");
                    return false;
                }

                productQuantities[i] += quantity;
                return true;
            }
        }

        if (count == 3) {
            System.out.println("Cart is full");
            return false;
        }

        products[count] = p;
        productQuantities[count] = quantity;

        count++;

        return true;
    }

    // Remove product
    boolean remove(int id) {

        for (int i = 0; i < count; i++) {

            if (products[i].id == id) {

                for (int j = i; j < count - 1; j++) {

                    products[j] = products[j + 1];
                    productQuantities[j] = productQuantities[j + 1];
                }

                count--;

                products[count] = null;
                productQuantities[count] = 0;

                return true;
            }
        }

        System.out.println("Product not found in cart");
        return false;
    }

    // Calculate subtotal
    double subtotal() {

        double total = 0;

        for (int i = 0; i < count; i++) {

            total += products[i].price * productQuantities[i];
        }

        return total;
    }

    // Update stock after successful checkout

    boolean stockUpdate() {

        try (Connection con = DBConnection.getConnection()) {

            if (con == null) {
                return false;
            }

            // Start transaction
            con.setAutoCommit(false);

            try {

                String query = "UPDATE products SET stock = stock - ? " +
                        "WHERE id = ? AND stock >= ?";

                PreparedStatement ps = con.prepareStatement(query);

                // Update stock for every product in the cart
                for (int i = 0; i < count; i++) {

                    ps.setInt(1, productQuantities[i]);
                    ps.setInt(2, products[i].id);
                    ps.setInt(3, productQuantities[i]);

                    int rowsUpdated = ps.executeUpdate();

                    if (rowsUpdated == 0) {
                        throw new SQLException(
                                "Insufficient stock for " + products[i].name);
                    }
                }

                // Save all stock changes together
                con.commit();

                // Update Java objects after successful commit
                for (int i = 0; i < count; i++) {
                    products[i].stock -= productQuantities[i];
                }

                ps.close();

                System.out.println("Database stock updated successfully!");

                return true;

            } catch (SQLException e) {

                // Undo all database changes if anything fails
                con.rollback();

                System.out.println("Stock update failed: " + e.getMessage());

                return false;
            }

        } catch (SQLException e) {

            System.out.println("Database error: " + e.getMessage());

            return false;
        }
    }
}

class Bill {
    static int countBill = 1001;

    int billId;
    String customer;
    CustomerA customerDetails;
    cart cart;
    boolean couponStatus = false;

    Bill() {
        billId = countBill++;
        cart = new cart();
    }

    void preview() {
        System.out.println("\n------ BILL PREVIEW ------");

        System.out.println("Bill ID: " + billId);
        System.out.println("Customer Name: " + customer);

        for (int i = 0; i < cart.count; i++) {

            System.out.println("\nProduct ID: " + cart.products[i].id);
            System.out.println("Product Name: " + cart.products[i].name);
            System.out.println("Price: " + cart.products[i].price);
            System.out.println("Quantity: " + cart.productQuantities[i]);

            double lineTotal = cart.products[i].price * cart.productQuantities[i];

            System.out.println("Line Total: " + lineTotal);
        }

        System.out.println("\nSubtotal: " + cart.subtotal());
        System.out.println("Coupon Applied: " + couponStatus);
    }

    boolean saveBillAndItems(double discountedAmount) {

        String billQuery = "INSERT INTO bills " +
                "(customer_id, subtotal, discount_amount, coupon_applied, discounted_amount) " +
                "VALUES (?, ?, ?, ?, ?) RETURNING bill_id";

        String stockQuery = "UPDATE products SET stock = stock - ? " +
                "WHERE id = ? AND stock >= ?";

        String itemQuery = "INSERT INTO bill_items " +
                "(bill_id, product_id, quantity, unit_price, line_total) " +
                "VALUES (?, ?, ?, ?, ?)";

        try (Connection con = DBConnection.getConnection()) {

            if (con == null) {
                return false;
            }

            con.setAutoCommit(false);

            try {
                double subtotal = cart.subtotal();
                double discountAmount = subtotal - discountedAmount;

                // Save bill and get database-generated bill ID
                try (PreparedStatement ps = con.prepareStatement(billQuery)) {

                    ps.setInt(1, customerDetails.customerId);
                    ps.setDouble(2, subtotal);
                    ps.setDouble(3, discountAmount);
                    ps.setBoolean(4, couponStatus);
                    ps.setDouble(5, discountedAmount);

                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            billId = rs.getInt("bill_id");
                        } else {
                            throw new SQLException("Bill ID was not generated.");
                        }
                    }
                }

                // Update stock and save bill items
                try (PreparedStatement stockPs = con.prepareStatement(stockQuery);
                        PreparedStatement itemPs = con.prepareStatement(itemQuery)) {

                    for (int i = 0; i < cart.count; i++) {

                        int quantity = cart.productQuantities[i];
                        product p = cart.products[i];

                        stockPs.setInt(1, quantity);
                        stockPs.setInt(2, p.id);
                        stockPs.setInt(3, quantity);

                        if (stockPs.executeUpdate() == 0) {
                            throw new SQLException(
                                    "Insufficient stock for " + p.name);
                        }

                        itemPs.setInt(1, billId);
                        itemPs.setInt(2, p.id);
                        itemPs.setInt(3, quantity);
                        itemPs.setDouble(4, p.price);
                        itemPs.setDouble(5, p.price * quantity);

                        itemPs.executeUpdate();
                    }
                }

                con.commit();

                // Update Java objects after successful database commit
                for (int i = 0; i < cart.count; i++) {
                    cart.products[i].stock -= cart.productQuantities[i];
                }

                System.out.println("Bill and bill items saved successfully!");
                System.out.println("Database Bill ID: " + billId);

                return true;

            } catch (SQLException e) {

                con.rollback();
                System.out.println("Bill saving failed: " + e.getMessage());

                return false;
            }

        } catch (SQLException e) {

            System.out.println("Database error: " + e.getMessage());
            return false;
        }
    }
}

abstract class CustomerA {

    int customerId;
    String customerName;

    CustomerA(int customerId, String customerName) {
        this.customerId = customerId;
        this.customerName = customerName;
    }

    abstract double discountRate();

    boolean saveCustomer() {

        String query = "INSERT INTO customers " +
                "(customer_name, customer_type) VALUES (?, ?) RETURNING customer_id";

        String type;

        if (this instanceof primumCustomer) {
            type = "Premium";
        } else {
            type = "Regular";
        }

        try (Connection con = DBConnection.getConnection();
                PreparedStatement ps = con.prepareStatement(query)) {

            ps.setString(1, customerName);
            ps.setString(2, type);

            try (ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {
                    customerId = rs.getInt("customer_id");
                }
            }

            System.out.println("Customer saved successfully!");
            System.out.println("Generated Customer ID: " + customerId);

            return true;

        } catch (SQLException e) {
            System.out.println("Error saving customer: " + e.getMessage());
            return false;
        }
    }
}

class regularCustomer extends CustomerA {

    regularCustomer(int customerId, String customerName) {
        super(customerId, customerName);
    }

    @Override
    double discountRate() {
        return 0.05;
    }
}

class primumCustomer extends CustomerA {

    primumCustomer(int customerId, String customerName) {
        super(customerId, customerName);
    }

    @Override
    double discountRate() {
        return 0.15;
    }
}

interface receipt {
    void generateReceipt();
}

abstract class payment implements receipt {

    double paymentAmount;
    double totalAmount;

    abstract void calculateFee();

    boolean savePayment(int billId, String method) {

        String query = "INSERT INTO payments " +
                "(bill_id, payment_method, payment_amount, payment_fee, final_amount, payment_status) " +
                "VALUES (?, ?, ?, ?, ?, ?)";

        String status;

        if (this instanceof cashpayment) {
            status = "Pending";
        } else {
            status = "Successful";
        }

        try (Connection con = DBConnection.getConnection()) {

            if (con == null) {
                return false;
            }

            try (PreparedStatement ps = con.prepareStatement(query)) {

                ps.setInt(1, billId);
                ps.setString(2, method);
                ps.setDouble(3, paymentAmount);
                ps.setDouble(4, totalAmount - paymentAmount);
                ps.setDouble(5, totalAmount);
                ps.setString(6, status);

                ps.executeUpdate();

                System.out.println("Payment details saved successfully!");
                return true;
            }

        } catch (SQLException e) {
            System.out.println("Error saving payment: " + e.getMessage());
            return false;
        }
    }
}

class upipayment extends payment {

    @Override
    void calculateFee() {
        double fee = 0;
        totalAmount = paymentAmount + fee;
    }

    @Override
    public void generateReceipt() {
        System.out.println("\nUPI Payment Receipt");
        System.out.println("Payment Amount: " + paymentAmount);
        System.out.println("UPI Fee: 0");
        System.out.println("Final Amount: " + totalAmount);
        System.out.println("Payment: UPI (simulated successfully)");
    }
}

class cardpayment extends payment {

    @Override
    void calculateFee() {
        double fee = paymentAmount * 0.02;
        totalAmount = paymentAmount + fee;
    }

    @Override
    public void generateReceipt() {
        System.out.println("\nCard Payment Receipt");
        System.out.println("Payment Amount: " + paymentAmount);
        System.out.println("Card Fee (2%): " + (totalAmount - paymentAmount));
        System.out.println("Final Amount: " + totalAmount);
        System.out.println("Payment: Card (simulated successfully)");
    }
}

class cashpayment extends payment {

    @Override
    void calculateFee() {
        double fee = 50;
        totalAmount = paymentAmount + fee;
    }

    @Override
    public void generateReceipt() {
        System.out.println("\nCash Payment Receipt");
        System.out.println("Payment Amount: " + paymentAmount);
        System.out.println("Cash Fee: 50");
        System.out.println("Final Amount: " + totalAmount);
        System.out.println("Payment: Cash (collection pending)");
    }
}

class discount {

    double apply(double amount, double rate) {

        double discountAmount = amount * rate;

        double finalAmount = amount - discountAmount;

        return finalAmount;
    }

    double apply(double amount, double rate, double couponrate) {

        double discountAmount = amount * rate;

        double amountAfterDiscount = amount - discountAmount;

        double couponDiscount = amountAfterDiscount * couponrate;

        double finalAmount = amountAfterDiscount - couponDiscount;

        return finalAmount;
    }
}

public class Main {

    public static void main(String[] args) {

        Scanner input = new Scanner(System.in);

        // Product catalogue
        product[] catalogue = product.loadProducts();
        System.out.println("Products loaded: " + catalogue.length);
        System.out.println("\n===== PRODUCTS FROM SUPABASE =====");
        for (int i = 0; i < catalogue.length; i++) {
            catalogue[i].stockdisplay();
            System.out.println("----------------------");
        }

        int choice;

        do {
            System.out.println("\n========== RETAIL BILLING SYSTEM ==========");
            System.out.println("1. Create New Bill");
            System.out.println("2. Exit");
            System.out.print("Enter choice: ");

            choice = input.nextInt();

            if (choice == 1) {

                // Customer details
                System.out.println("\n===== CREATE NEW BILL =====");

                System.out.print("Enter Customer Name: ");
                String customerName = input.nextLine();
                input.nextLine();

                System.out.println("1. Regular Customer");
                System.out.println("2. Premium Customer");
                System.out.print("Enter customer type: ");

                int customerType = input.nextInt();

                CustomerA customer;

                if (customerType == 1) {
                    customer = new regularCustomer(0, customerName);
                } else if (customerType == 2) {
                    customer = new primumCustomer(0, customerName);
                } else {
                    System.out.println("Invalid customer type.");
                    continue;
                }
                // Save customer in Supabase
                if (!customer.saveCustomer()) {
                    System.out.println("Customer could not be saved. Bill creation cancelled.");
                    continue;
                }

                Bill b = new Bill();
                b.customer = customerName;
                b.customerDetails = customer;

                System.out.println("\nBill created successfully!");
                System.out.println("Bill ID: " + b.billId);
                System.out.println("Customer ID: " + customer.customerId);
                System.out.println("Customer Name: " + customer.customerName);

                // Bill menu
                int billChoice;

                do {
                    System.out.println("\n========== BILL MENU ==========");
                    System.out.println("1. View Products");
                    System.out.println("2. Add Product");
                    System.out.println("3. Remove Product");
                    System.out.println("4. View Bill");
                    System.out.println("5. Apply Coupon");
                    System.out.println("6. Checkout");
                    System.out.println("7. Cancel Bill");
                    System.out.print("Enter choice: ");

                    billChoice = input.nextInt();

                    // 1. View products
                    if (billChoice == 1) {

                        System.out.println("\n===== AVAILABLE PRODUCTS =====");

                        for (int i = 0; i < catalogue.length; i++) {
                            catalogue[i].stockdisplay();
                            System.out.println("----------------------");
                        }
                    }

                    // 2. Add product
                    else if (billChoice == 2) {

                        System.out.print("Enter product ID: ");
                        int id = input.nextInt();

                        product selected = null;

                        for (int i = 0; i < catalogue.length; i++) {
                            if (catalogue[i].id == id) {
                                selected = catalogue[i];
                                break;
                            }
                        }

                        if (selected == null) {
                            System.out.println("Invalid Product ID");
                        } else {
                            System.out.print("Enter quantity: ");
                            int quantity = input.nextInt();

                            if (b.cart.add(selected, quantity)) {
                                System.out.println("Product added successfully.");
                            }
                        }
                    }

                    // 3. Remove product
                    else if (billChoice == 3) {

                        System.out.print("Enter product ID to remove: ");
                        int id = input.nextInt();

                        if (b.cart.remove(id)) {
                            System.out.println("Product removed successfully.");
                        } else {
                            System.out.println("Product not found in cart.");
                        }
                    }

                    // 4. View bill
                    else if (billChoice == 4) {

                        b.preview();

                        double amount = b.cart.subtotal();

                        discount d = new discount();

                        double finalAmount;

                        if (b.couponStatus) {
                            finalAmount = d.apply(
                                    amount, customer.discountRate(), 0.05);
                        } else {
                            finalAmount = d.apply(
                                    amount, customer.discountRate());
                        }

                        System.out.printf("Net Amount: %.2f%n", finalAmount);
                    }

                    // 5. Apply coupon
                    else if (billChoice == 5) {

                        if (b.couponStatus) {
                            System.out.println("Coupon already applied.");
                        } else {
                            b.couponStatus = true;
                            System.out.println("Coupon applied successfully!");
                            System.out.println("Additional 5% discount applied.");
                        }
                    }

                    // 6. Checkout
                    else if (billChoice == 6) {

                        if (b.cart.count == 0) {
                            System.out.println("Cart is empty. Add products first.");
                        } else {

                            b.preview();

                            double amount = b.cart.subtotal();

                            discount d = new discount();

                            double discountedAmount;

                            if (b.couponStatus) {
                                discountedAmount = d.apply(
                                        amount, customer.discountRate(), 0.05);
                            } else {
                                discountedAmount = d.apply(
                                        amount, customer.discountRate());
                            }

                            System.out.printf(
                                    "Discounted Amount: %.2f%n",
                                    discountedAmount);

                            System.out.println("\n===== PAYMENT MENU =====");
                            System.out.println("1. UPI");
                            System.out.println("2. Credit Card");
                            System.out.println("3. Cash on Delivery");
                            System.out.print("Choose payment method: ");

                            int paymentChoice = input.nextInt();

                            payment pay;
                            String method;

                            if (paymentChoice == 1) {
                                pay = new upipayment();
                                pay.paymentAmount = discountedAmount;
                                method = "UPI";

                            } else if (paymentChoice == 2) {
                                pay = new cardpayment();
                                pay.paymentAmount = discountedAmount;
                                method = "Card";

                            } else if (paymentChoice == 3) {
                                pay = new cashpayment();
                                pay.paymentAmount = discountedAmount;
                                method = "Cash on Delivery";

                            } else {
                                System.out.println("Invalid payment method.");
                                continue;
                            }
                            pay.calculateFee();

                            System.out.printf(
                                    "Final Payable Amount: %.2f%n",
                                    pay.totalAmount);

                            System.out.print(
                                    "Confirm checkout? (Y/N): ");

                            char confirm = input.next().charAt(0);

                            if (confirm == 'Y' || confirm == 'y') {

                                if (b.saveBillAndItems(discountedAmount)) {

                                    System.out.println("\n========== FINAL INVOICE ==========");

                                    b.preview();

                                    System.out.printf(
                                            "Discounted Amount: %.2f%n",
                                            discountedAmount);

                                    System.out.printf(
                                            "Final Payable: %.2f%n",
                                            pay.totalAmount);

                                    pay.generateReceipt();

                                    System.out.println("\n===== REMAINING STOCK =====");

                                    for (int i = 0; i < catalogue.length; i++) {
                                        catalogue[i].stockdisplay();
                                    }

                                    System.out.println(
                                            "\nBill closed. Returning to main menu...");

                                    billChoice = 7;

                                } else {
                                    System.out.println(
                                            "Stock unavailable. Please update your cart.");
                                }

                            } else if (confirm == 'N' || confirm == 'n') {
                                System.out.println(
                                        "Checkout cancelled. Returning to bill menu.");
                            } else {
                                System.out.println("Invalid confirmation.");
                            }
                        }
                    }

                    // 7. Cancel bill
                    else if (billChoice == 7) {
                        System.out.println("Bill cancelled.");
                    }

                    else {
                        System.out.println("Invalid bill menu choice.");
                    }

                } while (billChoice != 7);

            } else if (choice == 2) {

                System.out.println("Thank you for using the Retail Billing System!");

            } else {

                System.out.println("Invalid choice. Please try again.");
            }

        } while (choice != 2);

        input.close();
    }
}