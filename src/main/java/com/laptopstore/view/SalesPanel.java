package com.laptopstore.view;

import com.laptopstore.dao.JdbcLaptopDAO;
import com.laptopstore.dao.LaptopDAO;
import com.laptopstore.model.Laptop;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

public class SalesPanel extends JPanel {
    private LaptopDAO laptopDAO;
    private JTable laptopTable;
    private JTable cartTable;
    private DefaultTableModel laptopModel;
    private DefaultTableModel cartModel;
    private JLabel lblTotalAmount;
    private JButton btnAddToCart;
    private JButton btnRemoveCart;
    private JButton btnCheckout;
    private JTextField txtSearch;
    private final com.laptopstore.model.Account currentAccount;
    private final java.util.Map<Integer, java.math.BigDecimal> priceById = new java.util.HashMap<>();   // giá trong bảng kho
    private final java.util.Map<Integer, java.math.BigDecimal> cartPrices = new java.util.HashMap<>();  // giá lúc thêm vào giỏ
    private int loadSeq = 0;

    // Sửa dòng khai báo currencyFormat ở đầu class thành:
    private NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("vi-VN"));

    public SalesPanel(com.laptopstore.model.Account account) {
        this.currentAccount = account;
        this.laptopDAO = new JdbcLaptopDAO();
        setLayout(new BorderLayout(10, 10));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        initUI();
        reloadLaptops("");
    }

    private void initUI() {
        // --- BÊN TRÁI: Danh sách Laptop kho ---
        JPanel leftPanel = new JPanel(new BorderLayout(5, 5));
        leftPanel.setBorder(BorderFactory.createTitledBorder("Danh sách Laptop khả dụng"));

        JPanel searchPanel = new JPanel(new BorderLayout(5, 5));
        txtSearch = new JTextField();
        JButton btnSearch = new JButton("Tìm kiếm");
        btnSearch.addActionListener(e -> reloadLaptops(txtSearch.getText().trim()));
        searchPanel.add(new JLabel("Tìm tên/mã: "), BorderLayout.WEST);
        searchPanel.add(txtSearch, BorderLayout.CENTER);
        searchPanel.add(btnSearch, BorderLayout.EAST);
        leftPanel.add(searchPanel, BorderLayout.NORTH);

        String[] laptopCols = {"Mã ID", "Tên Laptop", "Đơn giá", "Tồn kho"};
        laptopModel = new DefaultTableModel(laptopCols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) { return false; }
        };
        laptopTable = new JTable(laptopModel);
        leftPanel.add(new JScrollPane(laptopTable), BorderLayout.CENTER);

        btnAddToCart = new JButton(" Thêm vào giỏ hàng");
        btnAddToCart.setPreferredSize(new Dimension(0, 40));
        btnAddToCart.addActionListener(e -> addToCart());
        leftPanel.add(btnAddToCart, BorderLayout.SOUTH);

        // --- BÊN PHẢI: Giỏ hàng & Thanh toán ---
        JPanel rightPanel = new JPanel(new BorderLayout(5, 5));
        rightPanel.setBorder(BorderFactory.createTitledBorder("Giỏ hàng của khách"));

        String[] cartCols = {"ID", "Tên Laptop", "Số lượng", "Đơn giá", "Thành tiền"};
        cartModel = new DefaultTableModel(cartCols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) { return false; }
        };
        cartTable = new JTable(cartModel);
        rightPanel.add(new JScrollPane(cartTable), BorderLayout.CENTER);

        JPanel checkoutPanel = new JPanel(new GridLayout(3, 1, 5, 5));
        
        JPanel totalPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        totalPanel.add(new JLabel("Tổng tiền: "));
        lblTotalAmount = new JLabel("0 VNĐ");
        lblTotalAmount.setFont(new Font("Segoe UI", Font.BOLD, 16));
        lblTotalAmount.setForeground(Color.RED);
        totalPanel.add(lblTotalAmount);

        btnRemoveCart = new JButton("Xóa khỏi giỏ");
        btnRemoveCart.addActionListener(e -> removeFromCart());

        btnCheckout = new JButton("Thanh toán & Xuất kho");
        btnCheckout.setPreferredSize(new Dimension(0, 45));
        btnCheckout.setFont(new Font("Segoe UI", Font.BOLD, 14));
        btnCheckout.addActionListener(e -> processCheckout());

        JPanel cartActions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        cartActions.add(btnRemoveCart);

        checkoutPanel.add(totalPanel);
        checkoutPanel.add(cartActions);
        checkoutPanel.add(btnCheckout);
        rightPanel.add(checkoutPanel, BorderLayout.SOUTH);

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        splitPane.setResizeWeight(0.5);
        add(splitPane, BorderLayout.CENTER);
    }

    public void refresh() {
        reloadLaptops(txtSearch.getText().trim());
    }

    // Tải/tìm laptop ở luồng nền để giao diện không bị đơ
    private void reloadLaptops(String keyword) {
        final int seq = ++loadSeq;
        new SwingWorker<List<Laptop>, Void>() {
            @Override
            protected List<Laptop> doInBackground() throws Exception {
                return keyword.isEmpty() ? laptopDAO.findAll() : laptopDAO.search(keyword);
            }

            @Override
            protected void done() {
                if (seq != loadSeq) return; // đã có lần tải mới hơn, bỏ kết quả cũ
                try {
                    List<Laptop> list = get();
                    laptopModel.setRowCount(0);
                    priceById.clear();
                    for (Laptop l : list) {
                        if (l.getQuantity() > 0) {
                            priceById.put(l.getLaptopId(), l.getPrice());
                            laptopModel.addRow(new Object[]{
                                    l.getLaptopId(), l.getLaptopName(),
                                    currencyFormat.format(l.getPrice()), l.getQuantity()
                            });
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (java.util.concurrent.ExecutionException e) {
                    JOptionPane.showMessageDialog(SalesPanel.this, "Lỗi tải dữ liệu kho: " + rootMessage(e));
                }
            }
        }.execute();
    }

    private static String rootMessage(Exception e) {
        Throwable t = e.getCause() != null ? e.getCause() : e;
        return t.getMessage();
    }

    private void addToCart() {
        int selectedRow = laptopTable.getSelectedRow();
        if (selectedRow == -1) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn một laptop trong bảng để thêm!");
            return;
        }

        int laptopId = (int) laptopModel.getValueAt(selectedRow, 0);
        String name = (String) laptopModel.getValueAt(selectedRow, 1);
        int stock = (int) laptopModel.getValueAt(selectedRow, 3);
        java.math.BigDecimal price = priceById.get(laptopId);
        if (price == null) {
            JOptionPane.showMessageDialog(this, "Dữ liệu chưa được cập nhật, vui lòng thử lại!");
            return;
        }

        String inputQty = JOptionPane.showInputDialog(this, "Nhập số lượng mua (Tồn kho: " + stock + "):", "1");
        if (inputQty == null || inputQty.trim().isEmpty()) return;

        int qty;
        try {
            qty = Integer.parseInt(inputQty.trim());
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Số lượng phải là số nguyên!");
            return;
        }
        if (qty <= 0 || qty > stock) {
            JOptionPane.showMessageDialog(this, "Số lượng không hợp lệ hoặc vượt quá tồn kho!");
            return;
        }

        // Đã có trong giỏ thì cộng dồn (giữ nguyên giá lúc thêm lần đầu)
        for (int i = 0; i < cartModel.getRowCount(); i++) {
            if ((int) cartModel.getValueAt(i, 0) == laptopId) {
                int newQty = (int) cartModel.getValueAt(i, 2) + qty;
                if (newQty > stock) {
                    JOptionPane.showMessageDialog(this, "Tổng số lượng vượt quá tồn kho hiện có!");
                    return;
                }
                java.math.BigDecimal unit = cartPrices.get(laptopId);
                cartModel.setValueAt(newQty, i, 2);
                cartModel.setValueAt(currencyFormat.format(unit.multiply(java.math.BigDecimal.valueOf(newQty))), i, 4);
                updateCartTotal();
                return;
            }
        }

        cartPrices.put(laptopId, price);
        cartModel.addRow(new Object[]{
                laptopId, name, qty,
                currencyFormat.format(price),
                currencyFormat.format(price.multiply(java.math.BigDecimal.valueOf(qty)))
        });
        updateCartTotal();
    }

    private void removeFromCart() {
        int selectedRow = cartTable.getSelectedRow();
        if (selectedRow != -1) {
            cartPrices.remove((int) cartModel.getValueAt(selectedRow, 0));
            cartModel.removeRow(selectedRow);
            updateCartTotal();
        }
    }

    // Tính tổng từ chính giỏ hàng, không truy vấn DB
    private void updateCartTotal() {
        java.math.BigDecimal totalSum = java.math.BigDecimal.ZERO;
        for (int i = 0; i < cartModel.getRowCount(); i++) {
            int laptopId = (int) cartModel.getValueAt(i, 0);
            int qty = (int) cartModel.getValueAt(i, 2);
            totalSum = totalSum.add(cartPrices.get(laptopId).multiply(java.math.BigDecimal.valueOf(qty)));
        }
        lblTotalAmount.setText(currencyFormat.format(totalSum));
    }

    private void processCheckout() {
        if (cartModel.getRowCount() == 0) return;
        int confirm = JOptionPane.showConfirmDialog(this, "Thanh toán tổng: " + lblTotalAmount.getText() + "?",
                "Xác nhận", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) return;

        String name = JOptionPane.showInputDialog(this, "Tên khách hàng (có thể bỏ trống):");
        if (name == null) return;
        String phone = JOptionPane.showInputDialog(this, "Số điện thoại khách (dùng để tra cứu bảo hành):");
        if (phone == null) return;

        final List<int[]> items = new java.util.ArrayList<>();
        for (int i = 0; i < cartModel.getRowCount(); i++) {
            items.add(new int[]{(int) cartModel.getValueAt(i, 0), (int) cartModel.getValueAt(i, 2)});
        }
        final Integer accountId = currentAccount == null ? null : currentAccount.getId();
        final String customerName = name.trim().isEmpty() ? null : name.trim();
        final String customerPhone = phone.trim().isEmpty() ? null : phone.trim();

        btnCheckout.setEnabled(false);
        new SwingWorker<Integer, Void>() {
            @Override
            protected Integer doInBackground() throws Exception {
                return new com.laptopstore.service.StockService()
                        .checkout(items, accountId, customerName, customerPhone);
            }

            @Override
            protected void done() {
                btnCheckout.setEnabled(true);
                try {
                    int invoiceId = get();
                    JOptionPane.showMessageDialog(SalesPanel.this, "Thanh toán thành công! Mã hóa đơn: " + invoiceId);
                    cartModel.setRowCount(0);
                    cartPrices.clear();
                    updateCartTotal();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (java.util.concurrent.ExecutionException e) {
                    // Transaction đã rollback: kho và hóa đơn không bị thay đổi
                    JOptionPane.showMessageDialog(SalesPanel.this, "Thanh toán thất bại: " + rootMessage(e));
                }
                reloadLaptops(txtSearch.getText().trim());
            }
        }.execute();
    }
}