# LaptopStore – Phần mềm quản lý cửa hàng laptop

Ứng dụng desktop (Java Swing) hỗ trợ cửa hàng laptop quản lý sản phẩm, tồn kho, bán hàng, bảo hành và tư vấn khách hàng bằng AI.

## Tính năng

| Module | Mô tả |
|---|---|
| Đăng nhập / Đăng ký | Mật khẩu băm PBKDF2-HMAC-SHA256 + salt; đăng ký công khai chỉ tạo tài khoản `STAFF`, `ADMIN` do quản trị cấp trong DB |
| Quản lý Laptop & Kho | Xem, tìm kiếm laptop và xem lịch sử kho (mọi vai trò); thêm, sửa, xóa, nhập/xuất kho (chỉ ADMIN) |
| Bán hàng | Chọn máy vào giỏ, thanh toán: trừ kho, tạo hóa đơn, ghi lịch sử và tạo phiếu bảo hành trong **một transaction** (lỗi thì rollback toàn bộ) |
| Bảo hành | Tra cứu theo SĐT / mã hóa đơn / serial; cập nhật trạng thái; tự đánh dấu hết hạn (12 tháng) |
| Tư vấn AI | Trợ lý gợi ý máy phù hợp dựa trên dữ liệu kho thực tế (OpenRouter) |
| Trang chủ | Thống kê nhanh: doanh thu hôm nay, tồn kho... |

## Phân quyền

| Chức năng | ADMIN | STAFF |
|---|:---:|:---:|
| Bán hàng, tra cứu / cập nhật bảo hành, Tư vấn AI, trang chủ | ✔ | ✔ |
| Xem danh sách, tìm kiếm laptop, xem lịch sử kho | ✔ | ✔ |
| Thêm, sửa, xóa laptop | ✔ | ✘ |
| Nhập kho, xuất kho thủ công | ✔ | ✘ |

Với STAFF, các nút bị vô hiệu hóa và hiện chú thích khi rê chuột.

## Công nghệ

- Java 17, Swing + [FlatLaf](https://www.formdev.com/flatlaf/) 3.4.1
- MySQL 8 + JDBC (`mysql-connector-j` 8.3.0)
- Gson 2.13.2, JUnit 4.13.2
- Maven
- OpenRouter API cho trợ lý AI

## Cấu trúc thư mục

```
LaptopStore
├── database/                 # schema.sql, sample_data.sql, v1_create_warranty.sql, migrations/
├── docs/                     # CLASS_SPEC.md, INTERFACE_CONTRACT.md
└── src/main/java/com/laptopstore
    ├── config/               # DatabaseConnection (đọc config, mở kết nối)
    ├── model/                # Laptop, Account, Warranty, StockMovement...
    ├── dao/                  # Interface + cài đặt JDBC (Jdbc*DAO, WarrantyDAO...)
    ├── service/              # Nghiệp vụ: AuthService, StockService, WarrantyService, AIService
    └── view/                 # Giao diện Swing: LoginFrame, MainFrame, các Panel
```

Kiến trúc phân lớp: `view → service → dao → MySQL`. Các thao tác cần toàn vẹn dữ liệu (bán hàng, nhập/xuất kho) dùng connection riêng và transaction.

## Cài đặt và chạy

### 1. Yêu cầu
JDK 17+, Maven 3.8+, MySQL 8.0.16+ (cần từ bản này để các ràng buộc `CHECK` có hiệu lực).

### 2. Tạo database
Chạy lần lượt trong MySQL (Workbench hoặc dòng lệnh):

```sql
SOURCE database/schema.sql;
SOURCE database/sample_data.sql;
SOURCE database/v1_create_warranty.sql;
```

> `database/migrations/001_update_laptop_stock.sql` chỉ dành cho database cũ tạo trước khi có cột `tags`. Với database mới, **không cần chạy** (sẽ báo trùng cột).

### 3. Cấu hình
Copy `src/main/resources/config.example.properties` thành `src/main/resources/config.properties` và điền thông tin:

```properties
db.url=jdbc:mysql://localhost:3306/laptop_store
db.username=root
db.password=<mật khẩu MySQL>

OPENAI_API_KEY=<key OpenRouter>      # chỉ cần nếu dùng Tư vấn AI
OPENAI_MODEL=openrouter/free
```

> **Không commit `config.properties`** (đã nằm trong `.gitignore`). Nếu lỡ lộ API key, hãy tạo key mới.

### 4. Chạy

```bash
mvn compile exec:java -Dexec.mainClass=com.laptopstore.Main
```

Hoặc mở project bằng IntelliJ / NetBeans / Eclipse và chạy class `com.laptopstore.Main`.

### 5. Tài khoản mẫu

| Username | Mật khẩu | Vai trò |
|---|---|---|
| `admin` | `123456` | ADMIN |
| `staff01` | `123456` | STAFF |

Dùng `staff01` để kiểm tra các chức năng bị giới hạn. Đổi mật khẩu mặc định nếu triển khai thật.

## Kiểm thử

```bash
mvn test
```

Hiện có test cho `AuthService`; các file `*Demo.java` trong `src/test` là chương trình chạy thủ công.

## Luồng thanh toán

1. Nhân viên chọn laptop, nhập số lượng, thêm vào giỏ.
2. Bấm **Thanh toán & Xuất kho**, nhập tên và SĐT khách.
3. `StockService.checkout` chạy trong một transaction: trừ kho (có điều kiện đủ hàng) → tạo hóa đơn → chi tiết hóa đơn → phiếu bảo hành (mỗi máy một phiếu) → lịch sử xuất kho.
4. Bất kỳ bước nào lỗi thì rollback, kho và hóa đơn không thay đổi.

## Nhóm thực hiện

| Họ tên | MSSV | Phụ trách |
|---|---|---|
| ... | ... | ... |

## Giấy phép

Dự án phục vụ mục đích học tập (bài tập lớn).
