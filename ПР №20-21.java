import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class Main {

    static final String JDBC_URL = "jdbc:postgresql://localhost:5432/testdb";
    static final String USER = "postgres";
    static final String PASS = "password";

    static final int ITERATIONS = 1000;


    static HikariDataSource createHikari() {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(JDBC_URL);
        config.setUsername(USER);
        config.setPassword(PASS);
        config.setMaximumPoolSize(10);
        config.setAutoCommit(false);
        return new HikariDataSource(config);
    }



    static void createUser(Connection con, String username, String email, double balance) throws SQLException {
        String sql = "INSERT INTO users(username, email, balance) VALUES (?, ?, ?)";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, email);
            ps.setDouble(3, balance);
            ps.executeUpdate();
        }
    }

    static double getBalance(Connection con, int userId) throws SQLException {
        String sql = "SELECT balance FROM users WHERE id = ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ResultSet rs = ps.executeQuery();
            rs.next();
            return rs.getDouble(1);
        }
    }

    static void transferMoney(Connection con, int from, int to, double amount) throws SQLException {
        try {
            con.setAutoCommit(false);

            String withdraw = "UPDATE users SET balance = balance - ? WHERE id = ?";
            String deposit  = "UPDATE users SET balance = balance + ? WHERE id = ?";
            String log      = "INSERT INTO transfers(from_user, to_user, amount) VALUES (?, ?, ?)";

            try (PreparedStatement w = con.prepareStatement(withdraw);
                 PreparedStatement d = con.prepareStatement(deposit);
                 PreparedStatement l = con.prepareStatement(log)) {

                w.setDouble(1, amount);
                w.setInt(2, from);
                w.executeUpdate();

                d.setDouble(1, amount);
                d.setInt(2, to);
                d.executeUpdate();

                l.setInt(1, from);
                l.setInt(2, to);
                l.setDouble(3, amount);
                l.executeUpdate();
            }

            con.commit();
        } catch (SQLException e) {
            con.rollback();
            throw e;
        }
    }


    static long testWithoutPool() throws Exception {
        long start = System.currentTimeMillis();

        for (int i = 0; i < ITERATIONS; i++) {
            try (Connection con = DriverManager.getConnection(JDBC_URL, USER, PASS)) {
                transferMoney(con, 1, 2, 1.0);
            }
        }

        return System.currentTimeMillis() - start;
    }

    static long testWithPool(HikariDataSource ds) throws Exception {
        long start = System.currentTimeMillis();

        for (int i = 0; i < ITERATIONS; i++) {
            try (Connection con = ds.getConnection()) {
                transferMoney(con, 1, 2, 1.0);
            }
        }

        return System.currentTimeMillis() - start;
    }


    public static void main(String[] args) throws Exception {


        try (Connection con = DriverManager.getConnection(JDBC_URL, USER, PASS)) {
            createUser(con, "alice", "a@mail.com", 10000);
            createUser(con, "bob", "b@mail.com", 10000);
        } catch (SQLException ignored) {}


        long noPoolTime = testWithoutPool();


        HikariDataSource ds = createHikari();
        long poolTime = testWithPool(ds);
        ds.close();

        System.out.println("\n=== PERFORMANCE COMPARISON ===");
        System.out.printf("Without pool: %d ms%n", noPoolTime);
        System.out.printf("With HikariCP: %d ms%n", poolTime);
    }
}
