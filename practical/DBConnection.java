package practical;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DBConnection {

    private static final String URL =
        System.getenv("SUPABASE_DB_URL");

    private static final String USER =
        System.getenv("SUPABASE_DB_USER");

    private static final String PASSWORD =
        System.getenv("SUPABASE_DB_PASSWORD");

    public static Connection getConnection() {

        try {
            if (URL == null || USER == null || PASSWORD == null) {
                throw new SQLException("Database environment variables are missing.");
            }

            Connection con = DriverManager.getConnection(URL, USER, PASSWORD);

            System.out.println("Supabase connected successfully!");

            return con;

        } catch (SQLException e) {
            System.out.println("Database connection failed: " + e.getMessage());
            return null;
        }
    }
}
