package com.laptopstore.service;

import com.laptopstore.config.DatabaseConnection;

import java.sql.Connection;
import java.sql.SQLException;

public class StockConnectionFactory {

    // Không cho tạo đối tượng trực tiếp
    private StockConnectionFactory() {
    }

    // Tạo một Connection mới cho mỗi transaction (cấu hình đọc tại DatabaseConnection)
    public static Connection openConnection() throws SQLException {
        return DatabaseConnection.newConnection();
    }
}
