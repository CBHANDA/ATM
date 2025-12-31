import java.sql.*;
import java.util.Scanner;
import java.util.Random;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Date;
import java.text.SimpleDateFormat;

public class ATMSimulation {
    // Database connection parameters
    private static final String DB_URL = "jdbc:mysql://localhost:3306/atm_simulation";
    private static final String DB_USER = "root";
    private static final String DB_PASSWORD = ""; // Change to your MySQL password
    
    // Email configuration (using a simple SMTP simulation)
    private static final String SMTP_HOST = "smtp.gmail.com";
    private static final String SMTP_PORT = "587";
    private static final String EMAIL_USER = "youremail@gmail.com"; // Change to your email
    private static final String EMAIL_PASSWORD = "yourpassword"; // Change to your email password
    
    private static Connection connection = null;
    private static Scanner scanner = new Scanner(System.in);
    private static String loggedInAccount = null;
    
    public static void main(String[] args) {
        try {
            // Establish database connection
            establishConnection();
            
            // Main menu loop
            boolean exit = false;
            while (!exit) {
                System.out.println("\n======= ATM SIMULATION SYSTEM =======");
                System.out.println("1. Register New Account");
                System.out.println("2. Login");
                System.out.println("3. Exit");
                System.out.println("======================================");
                System.out.print("Enter your choice: ");
                
                try {
                    int choice = Integer.parseInt(scanner.nextLine());
                    
                    switch (choice) {
                        case 1:
                            registerUser();
                            break;
                        case 2:
                            loginUser();
                            if (loggedInAccount != null) {
                                showTransactionMenu();
                            }
                            break;
                        case 3:
                            exit = true;
                            System.out.println("Thank you for using our ATM system. Goodbye!");
                            break;
                        default:
                            System.out.println("Invalid choice. Please try again.");
                    }
                } catch (NumberFormatException e) {
                    System.out.println("Please enter a valid number.");
                }
            }
            
        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
        } finally {
            closeConnection();
            scanner.close();
        }
    }
    
    // Database connection methods
    private static void establishConnection() throws SQLException {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            connection = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
            System.out.println("Connected to database successfully!");
        } catch (ClassNotFoundException e) {
            throw new SQLException("MySQL JDBC Driver not found.", e);
        }
    }
    
    private static void closeConnection() {
        if (connection != null) {
            try {
                connection.close();
                System.out.println("Database connection closed.");
            } catch (SQLException e) {
                System.out.println("Error closing connection: " + e.getMessage());
            }
        }
    }
    
    // User Registration
    private static void registerUser() {
        try {
            System.out.println("\n----- NEW USER REGISTRATION -----");
            
            // Collect user information
            System.out.print("Enter First Name: ");
            String firstName = scanner.nextLine();
            
            System.out.print("Enter Last Name: ");
            String lastName = scanner.nextLine();
            
            System.out.print("Enter Phone Number: ");
            String phoneNumber = scanner.nextLine();
            
            System.out.print("Enter Email: ");
            String email = scanner.nextLine();
            
            // Validate email format
            if (!isValidEmail(email)) {
                System.out.println("Invalid email format!");
                return;
            }
            
            // Check if email already exists
            if (emailExists(email)) {
                System.out.println("Email already registered!");
                return;
            }
            
            System.out.print("Enter Date of Birth (YYYY-MM-DD): ");
            String dob = scanner.nextLine();
            
            System.out.print("Enter Initial Deposit Amount: ");
            double initialDeposit;
            try {
                initialDeposit = Double.parseDouble(scanner.nextLine());
                if (initialDeposit < 0) {
                    System.out.println("Deposit amount cannot be negative!");
                    return;
                }
            } catch (NumberFormatException e) {
                System.out.println("Invalid amount entered!");
                return;
            }
            
            // Generate account number and PIN
            String accountNumber = generateAccountNumber();
            String pin = generatePIN();
            String hashedPin = hashPIN(pin);
            
            // Insert user into database
            String sql = "INSERT INTO users (first_name, last_name, phone_number, email, " +
                        "account_number, pin, date_of_birth, balance) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
            
            try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
                pstmt.setString(1, firstName);
                pstmt.setString(2, lastName);
                pstmt.setString(3, phoneNumber);
                pstmt.setString(4, email);
                pstmt.setString(5, accountNumber);
                pstmt.setString(6, hashedPin);
                pstmt.setDate(7, java.sql.Date.valueOf(dob));
                pstmt.setDouble(8, initialDeposit);
                
                int rowsInserted = pstmt.executeUpdate();
                if (rowsInserted > 0) {
                    System.out.println("\nRegistration successful!");
                    System.out.println("Account Number: " + accountNumber);
                    System.out.println("PIN: " + pin);
                    
                    // Send credentials via email
                    sendEmail(email, firstName, accountNumber, pin);
                    
                    // Log the initial deposit transaction
                    logTransaction(accountNumber, "DEPOSIT", initialDeposit);
                }
            }
            
        } catch (SQLException e) {
            System.out.println("Registration failed: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid date format. Use YYYY-MM-DD.");
        }
    }
    
    // User Login
    private static void loginUser() {
        try {
            System.out.println("\n----- USER LOGIN -----");
            
            System.out.print("Enter Account Number: ");
            String accountNumber = scanner.nextLine();
            
            System.out.print("Enter PIN: ");
            String pin = scanner.nextLine();
            
            String hashedPin = hashPIN(pin);
            
            String sql = "SELECT * FROM users WHERE account_number = ? AND pin = ?";
            
            try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
                pstmt.setString(1, accountNumber);
                pstmt.setString(2, hashedPin);
                
                ResultSet rs = pstmt.executeQuery();
                
                if (rs.next()) {
                    loggedInAccount = accountNumber;
                    String firstName = rs.getString("first_name");
                    System.out.println("\nLogin successful! Welcome, " + firstName + "!");
                    
                    // Log the login (balance check)
                    logTransaction(accountNumber, "BALANCE_CHECK", 0);
                } else {
                    System.out.println("Invalid account number or PIN!");
                }
            }
            
        } catch (SQLException e) {
            System.out.println("Login error: " + e.getMessage());
        }
    }
    
    // Transaction Menu
    private static void showTransactionMenu() {
        boolean logout = false;
        
        while (!logout && loggedInAccount != null) {
            System.out.println("\n----- TRANSACTION MENU -----");
            System.out.println("1. Check Balance");
            System.out.println("2. Deposit Money");
            System.out.println("3. Withdraw Money");
            System.out.println("4. View Transaction History");
            System.out.println("5. Logout");
            System.out.print("Enter your choice: ");
            
            try {
                int choice = Integer.parseInt(scanner.nextLine());
                
                switch (choice) {
                    case 1:
                        checkBalance();
                        break;
                    case 2:
                        depositMoney();
                        break;
                    case 3:
                        withdrawMoney();
                        break;
                    case 4:
                        viewTransactionHistory();
                        break;
                    case 5:
                        logout = true;
                        loggedInAccount = null;
                        System.out.println("Logged out successfully!");
                        break;
                    default:
                        System.out.println("Invalid choice!");
                }
            } catch (NumberFormatException e) {
                System.out.println("Please enter a valid number.");
            }
        }
    }
    
    // Check Balance
    private static void checkBalance() {
        try {
            String sql = "SELECT balance FROM users WHERE account_number = ?";
            
            try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
                pstmt.setString(1, loggedInAccount);
                
                ResultSet rs = pstmt.executeQuery();
                if (rs.next()) {
                    double balance = rs.getDouble("balance");
                    System.out.println("\nCurrent Balance: $" + String.format("%.2f", balance));
                    
                    // Log the balance check
                    logTransaction(loggedInAccount, "BALANCE_CHECK", 0);
                }
            }
        } catch (SQLException e) {
            System.out.println("Error checking balance: " + e.getMessage());
        }
    }
    
    // Deposit Money
    private static void depositMoney() {
        try {
            System.out.print("\nEnter deposit amount: $");
            double amount;
            
            try {
                amount = Double.parseDouble(scanner.nextLine());
                if (amount <= 0) {
                    System.out.println("Amount must be greater than 0!");
                    return;
                }
            } catch (NumberFormatException e) {
                System.out.println("Invalid amount!");
                return;
            }
            
            String sql = "UPDATE users SET balance = balance + ? WHERE account_number = ?";
            
            try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
                pstmt.setDouble(1, amount);
                pstmt.setString(2, loggedInAccount);
                
                int rowsUpdated = pstmt.executeUpdate();
                if (rowsUpdated > 0) {
                    System.out.println("Deposit successful! $" + String.format("%.2f", amount) + " deposited.");
                    
                    // Log the transaction
                    logTransaction(loggedInAccount, "DEPOSIT", amount);
                    
                    // Show new balance
                    checkBalance();
                }
            }
        } catch (SQLException e) {
            System.out.println("Deposit failed: " + e.getMessage());
        }
    }
    
    // Withdraw Money
    private static void withdrawMoney() {
        try {
            // First check current balance
            String checkBalanceSQL = "SELECT balance FROM users WHERE account_number = ?";
            double currentBalance = 0;
            
            try (PreparedStatement pstmt = connection.prepareStatement(checkBalanceSQL)) {
                pstmt.setString(1, loggedInAccount);
                ResultSet rs = pstmt.executeQuery();
                if (rs.next()) {
                    currentBalance = rs.getDouble("balance");
                }
            }
            
            System.out.print("\nEnter withdrawal amount: $");
            double amount;
            
            try {
                amount = Double.parseDouble(scanner.nextLine());
                if (amount <= 0) {
                    System.out.println("Amount must be greater than 0!");
                    return;
                }
                
                if (amount > currentBalance) {
                    System.out.println("Insufficient balance! Available: $" + String.format("%.2f", currentBalance));
                    return;
                }
            } catch (NumberFormatException e) {
                System.out.println("Invalid amount!");
                return;
            }
            
            String sql = "UPDATE users SET balance = balance - ? WHERE account_number = ?";
            
            try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
                pstmt.setDouble(1, amount);
                pstmt.setString(2, loggedInAccount);
                
                int rowsUpdated = pstmt.executeUpdate();
                if (rowsUpdated > 0) {
                    System.out.println("Withdrawal successful! $" + String.format("%.2f", amount) + " withdrawn.");
                    
                    // Log the transaction
                    logTransaction(loggedInAccount, "WITHDRAW", amount);
                    
                    // Show new balance
                    checkBalance();
                }
            }
        } catch (SQLException e) {
            System.out.println("Withdrawal failed: " + e.getMessage());
        }
    }
    
    // View Transaction History (Bonus)
    private static void viewTransactionHistory() {
        try {
            String sql = "SELECT * FROM transactions WHERE account_number = ? " +
                        "ORDER BY transaction_date DESC LIMIT 10";
            
            try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
                pstmt.setString(1, loggedInAccount);
                
                ResultSet rs = pstmt.executeQuery();
                
                System.out.println("\n----- LAST 10 TRANSACTIONS -----");
                System.out.printf("%-20s %-15s %-10s %s\n", 
                    "Date", "Type", "Amount", "Transaction ID");
                System.out.println("------------------------------------------------------------");
                
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
                boolean hasTransactions = false;
                
                while (rs.next()) {
                    hasTransactions = true;
                    Date transDate = rs.getTimestamp("transaction_date");
                    String type = rs.getString("transaction_type");
                    double amount = rs.getDouble("amount");
                    int transId = rs.getInt("transaction_id");
                    
                    System.out.printf("%-20s %-15s $%-9.2f %d\n",
                        sdf.format(transDate), type, amount, transId);
                }
                
                if (!hasTransactions) {
                    System.out.println("No transactions found.");
                }
            }
        } catch (SQLException e) {
            System.out.println("Error retrieving transaction history: " + e.getMessage());
        }
    }
    
    // Helper Methods
    private static String generateAccountNumber() throws SQLException {
        Random random = new Random();
        String accountNumber;
        
        // Keep generating until we find a unique account number
        do {
            accountNumber = String.format("%06d", random.nextInt(1000000));
        } while (accountNumberExists(accountNumber));
        
        return accountNumber;
    }
    
    private static boolean accountNumberExists(String accountNumber) throws SQLException {
        String sql = "SELECT 1 FROM users WHERE account_number = ?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, accountNumber);
            ResultSet rs = pstmt.executeQuery();
            return rs.next();
        }
    }
    
    private static boolean emailExists(String email) throws SQLException {
        String sql = "SELECT 1 FROM users WHERE email = ?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, email);
            ResultSet rs = pstmt.executeQuery();
            return rs.next();
        }
    }
    
    private static String generatePIN() {
        Random random = new Random();
        return String.format("%04d", random.nextInt(10000));
    }
    
    private static String hashPIN(String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(pin.getBytes());
            
            // Convert byte array to hexadecimal string
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            System.out.println("Error hashing PIN: " + e.getMessage());
            return pin; // Fallback to plain text (not recommended for production)
        }
    }
    
    private static boolean isValidEmail(String email) {
        String emailRegex = "^[A-Za-z0-9+_.-]+@(.+)$";
        return email.matches(emailRegex);
    }
    
    private static void logTransaction(String accountNumber, String type, double amount) {
        try {
            String sql = "INSERT INTO transactions (account_number, transaction_type, amount) " +
                        "VALUES (?, ?, ?)";
            
            try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
                pstmt.setString(1, accountNumber);
                pstmt.setString(2, type);
                pstmt.setDouble(3, amount);
                pstmt.executeUpdate();
            }
        } catch (SQLException e) {
            System.out.println("Error logging transaction: " + e.getMessage());
        }
    }
    
    // Simple email simulation (for demonstration)
    // In a real application, use JavaMail API with proper SMTP configuration
    private static void sendEmail(String toEmail, String firstName, String accountNumber, String pin) {
        System.out.println("\n----- SIMULATED EMAIL SENDING -----");
        System.out.println("To: " + toEmail);
        System.out.println("Subject: Welcome to ATM Simulation System");
        System.out.println("\nDear " + firstName + ",");
        System.out.println("\nYour account has been successfully created!");
        System.out.println("Account Number: " + accountNumber);
        System.out.println("PIN: " + pin);
        System.out.println("\nPlease keep this information secure.");
        System.out.println("Do not share your PIN with anyone.");
        System.out.println("\nThank you for choosing our service!");
        System.out.println("--------------------------------------");
        
        // For actual email sending, you would use:
        /*
        Properties props = new Properties();
        props.put("mail.smtp.host", SMTP_HOST);
        props.put("mail.smtp.port", SMTP_PORT);
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        
        Session session = Session.getInstance(props, new Authenticator() {
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(EMAIL_USER, EMAIL_PASSWORD);
            }
        });
        
        try {
            Message message = new MimeMessage(session);
            message.setFrom(new InternetAddress(EMAIL_USER));
            message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(toEmail));
            message.setSubject("Welcome to ATM Simulation System");
            message.setText("Your account number: " + accountNumber + "\nYour PIN: " + pin);
            
            Transport.send(message);
            System.out.println("Email sent successfully!");
        } catch (MessagingException e) {
            System.out.println("Failed to send email: " + e.getMessage());
        }
        */
    }
}