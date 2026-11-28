package com.laptopstore.config;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Nơi DUY NHẤT đọc config.properties và mở kết nối MySQL.
 *  - getConnection(): kết nối dùng chung cho DAO đọc/ghi đơn giản (tự nối lại nếu bị đóng/ngắt).
 *                     KHÔNG được đóng kết nối này ở nơi gọi.
 *  - newConnection(): kết nối mới hoàn toàn, dùng cho transaction. Nơi gọi tự đóng.
 */
public class DatabaseConnection {
    private static final long RECHECK_AFTER_MS = 30_000;

    private static Connection connection;
    private static long lastUsed;

    private DatabaseConnection() {
    }

    public static synchronized Connection getConnection() {
        try {
            long now = System.currentTimeMillis();
            if (connection == null
                    || connection.isClosed()
                    || (now - lastUsed > RECHECK_AFTER_MS && !connection.isValid(2))) {
                closeQuietly();
                connection = newConnection();
                System.out.println("Ket noi Database thanh cong!");
            }
            lastUsed = now;
            return connection;
        } catch (SQLException e) {
            System.out.println("Loi ket noi Database: " + e.getMessage());
            closeQuietly();
            connection = null;
            return null;
        }
    }

    public static Connection newConnection() throws SQLException {
        Properties props = loadConfig();
        String url = props.getProperty("db.url");
        String user = props.getProperty("db.username");
        String pass = props.getProperty("db.password");

        if (url == null || user == null) {
            throw new SQLException("Thiếu db.url hoặc db.username trong config.properties");
        }
        return DriverManager.getConnection(url, user, pass == null ? "" : pass);
    }

    private static Properties loadConfig() throws SQLException {
        Properties props = new Properties();
        try (InputStream in = openConfig()) {
            if (in == null) {
                throw new SQLException("Không tìm thấy config.properties");
            }
            props.load(in);
        } catch (IOException e) {
            throw new SQLException("Không thể đọc cấu hình MySQL", e);
        }
        return props;
    }

    // Ưu tiên classpath (chạy được cả khi đóng gói jar), dự phòng đường dẫn khi chạy từ IDE
    private static InputStream openConfig() throws IOException {
        InputStream in = DatabaseConnection.class.getClassLoader().getResourceAsStream("config.properties");
        if (in != null) return in;
        File f = new File("src/main/resources/config.properties");
        return f.exists() ? new FileInputStream(f) : null;
    }

    private static void closeQuietly() {
        try {
            if (connection != null) connection.close();
        } catch (SQLException ignored) {
        }
    }
}
