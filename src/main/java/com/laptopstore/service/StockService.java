package com.laptopstore.service;

import com.laptopstore.dao.LaptopDAO;
import com.laptopstore.dao.JdbcLaptopDAO;
import com.laptopstore.dao.StockMovementDAO;
import com.laptopstore.dao.JdbcStockMovementDAO;
import com.laptopstore.model.StockMovement;
import com.laptopstore.model.StockMovementType;
import com.laptopstore.model.Warranty;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;

public class StockService {

    private final LaptopDAO laptopDAO;
    private final StockMovementDAO movementDAO;
    private final WarrantyService warrantyService = new WarrantyService();

    // Constructor
    public StockService() {
        this.laptopDAO = new JdbcLaptopDAO();
        this.movementDAO = new JdbcStockMovementDAO();
    }

    // 1. Nhập kho
    public boolean importStock(
            int laptopId,
            Integer accountId,
            int quantity
    ) throws SQLException {

        return processStock(
                laptopId,
                accountId,
                quantity,
                StockMovementType.IMPORT
        );
    }

    // 2. Xuất kho
    public boolean exportStock(
            int laptopId,
            Integer accountId,
            int quantity
    ) throws SQLException {

        return processStock(
                laptopId,
                accountId,
                quantity,
                StockMovementType.EXPORT
        );
    }

    // 3. Xử lý giao dịch nhập hoặc xuất kho
    private boolean processStock(
            int laptopId,
            Integer accountId,
            int quantity,
            StockMovementType type
    ) throws SQLException {

        StockMovement movement = new StockMovement(
                laptopId,
                accountId,
                type,
                quantity
        );

        try (Connection conn = StockConnectionFactory.openConnection()) {
            conn.setAutoCommit(false);

            try {
                boolean updated;

                if (type == StockMovementType.IMPORT) {
                    updated = laptopDAO.increaseStock(conn, laptopId, quantity);
                } else if (type == StockMovementType.EXPORT) {
                    updated = laptopDAO.decreaseStock(conn, laptopId, quantity);
                } else {
                    throw new IllegalArgumentException("Loại giao dịch không hợp lệ");
                }

                if (!updated) {
                    conn.rollback();
                    return false;
                }

                movementDAO.insert(conn, movement);
                conn.commit();
                return true;

            } catch (SQLException | RuntimeException e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }
                throw e;
            }
        }
    }

    // 4. Thanh toán: trừ kho + tạo hóa đơn + tạo bảo hành + ghi lịch sử trong MỘT transaction.
    public int checkout(List<int[]> items, Integer accountId,
                        String customerName, String customerPhone) throws SQLException {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("Giỏ hàng trống");
        }
        try (Connection conn = StockConnectionFactory.openConnection()) {
            conn.setAutoCommit(false);
            try {
                BigDecimal total = BigDecimal.ZERO;
                BigDecimal[] prices = new BigDecimal[items.size()];

                // Bước 1: Trừ tồn kho và tính tổng tiền
                for (int i = 0; i < items.size(); i++) {
                    int laptopId = items.get(i)[0];
                    int qty = items.get(i)[1];
                    if (!laptopDAO.decreaseStock(conn, laptopId, qty)) {
                        throw new SQLException("Không đủ tồn kho hoặc không tìm thấy laptop có mã " + laptopId);
                    }
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT price FROM laptops WHERE laptop_id = ?")) {
                        ps.setInt(1, laptopId);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (!rs.next()) throw new SQLException("Không tìm thấy laptop " + laptopId);
                            prices[i] = rs.getBigDecimal(1);
                        }
                    }
                    total = total.add(prices[i].multiply(BigDecimal.valueOf(qty)));
                }

                // Bước 2: Lưu hóa đơn chính và lấy invoiceId
                int invoiceId;
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO invoices (account_id, customer_name, customer_phone, total_amount) VALUES (?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    if (accountId == null) ps.setNull(1, java.sql.Types.INTEGER);
                    else ps.setInt(1, accountId);
                    ps.setString(2, customerName);
                    ps.setString(3, customerPhone);
                    ps.setBigDecimal(4, total);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) throw new SQLException("Không lấy được mã hóa đơn");
                        invoiceId = keys.getInt(1);
                    }
                }

                // Bước 3: Lưu chi tiết hóa đơn và tự động tạo phiếu bảo hành
                LocalDate today = LocalDate.now();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO invoice_details (invoice_id, laptop_id, quantity, unit_price) VALUES (?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    for (int i = 0; i < items.size(); i++) {
                        ps.setInt(1, invoiceId);
                        ps.setInt(2, items.get(i)[0]);
                        ps.setInt(3, items.get(i)[1]);
                        ps.setBigDecimal(4, prices[i]);
                        ps.executeUpdate();

                        int detailId;
                        try (ResultSet detailKeys = ps.getGeneratedKeys()) {
                            if (!detailKeys.next()) {
                                throw new SQLException("Không lấy được mã chi tiết hóa đơn");
                            }
                            detailId = detailKeys.getInt(1);
                        }

                        Warranty w = new Warranty();
                        w.setInvoiceDetailId(detailId);
                        w.setStartDate(today);
                        w.setNote("Bảo hành chính hãng 12 tháng");
                        warrantyService.createWarranty(conn, w);
                    }
                }

                // Bước 4: Ghi lịch sử xuất kho
                for (int[] it : items) {
                    movementDAO.insert(conn, new StockMovement(it[0], accountId, StockMovementType.EXPORT, it[1]));
                }

                conn.commit();
                return invoiceId;
            } catch (SQLException | RuntimeException e) {
                try {
                    conn.rollback();
                } catch (SQLException re) {
                    e.addSuppressed(re);
                }
                throw e;
            }
        }
    }
}