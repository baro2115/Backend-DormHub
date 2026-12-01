# DormHub Backend


Backend của **DormHub — Hệ thống quản lý ký túc xá sinh viên**: REST API bằng Java 21 & Spring Boot 3.5.5, bao phủ toàn bộ nghiệp vụ nội trú — từ đăng ký ở ký túc xá, phân phòng, hợp đồng, đến hóa đơn điện nước, thanh toán qua ngân hàng, bảo trì và chatbot AI.


---

## 1. Tính năng chính

| Nhóm nghiệp vụ | Chi tiết |
|---|---|
|  **Xác thực & tài khoản** | Đăng ký + OTP qua email, đăng nhập JWT (access token 15 phút + refresh token qua cookie), quên/đổi mật khẩu, phân quyền `MANAGER` / `STUDENT` |
|  **Cơ sở vật chất** | Quản lý tòa nhà, phòng (sức chứa, giá, trạng thái, chính sách giới tính), tra cứu phòng trống cho khách/sinh viên |
|  **Đăng ký nội trú** | Sinh viên gửi đơn đăng ký → quản lý duyệt → gán phòng → tạo hợp đồng; hỗ trợ chọn phòng và xác nhận ngày check-in |
|  **Hợp đồng & vòng đời** | Tạo hợp đồng PDF, check-in/check-out, gia hạn, chuyển phòng, trả phòng (yêu cầu hoàn tất có duyệt/xác nhận hai bên, chống trùng yêu cầu bằng khóa biên) |
|  **Hóa đơn & thanh toán** | Tự động tạo hóa đơn hàng tháng theo lịch (tiền phòng + điện nước theo chỉ số đồng hồ), mã QR thanh toán, đồng bộ giao dịch ngân hàng qua Sepay (webhook + đối soát) |
|  **Bảo trì** | Sinh viên báo sự cố (kèm ảnh upload), quản lý xử lý và cập nhật trạng thái |
|  **Thông báo** | Gửi thông báo cho sinh viên theo tòa/phòng, đếm chưa đọc, đánh dấu đã đọc, lịch sử gửi của quản lý (không gửi trùng cho người nhận nhiều dòng phân phòng) |
|  **AI** | Chatbot hỏi đáp qua Groq API (`/api/v1/ai`), build.gradle có sẵn Spring AI (Ollama + pgvector) cho mở rộng |
|  **Dashboard** | Số liệu tổng hợp cho quản lý (`/api/v1/manager/dashboard`) |

## 2. Kiến trúc

Phân tầng chuẩn **Controller – Service – Repository**, mọi phản hồi bọc trong `ApiResponse` và dùng DTO (không trả entity ra ngoài):

```mermaid
flowchart LR
    FE[Frontend React] -->|HTTPS + JWT| SEC["Spring Security<br/>(JWT filter + phân quyền)"]
    SEC --> CTRL["Controller (29)<br/>/api/v1/**"]
    CTRL -->|request DTO| SVC["Service (31)<br/>nghiệp vụ + @Transactional"]
    SVC --> REPO["Repository<br/>(JPA + Specification)"]
    REPO --> DB[(PostgreSQL)]
    SVC --> EXT["Gmail SMTP · Cloudinary<br/>Sepay · Groq AI"]
    SCH["Scheduler ×4"] --> SVC
```

Các thành phần đặc biệt trong `com.dormhub`:

| Package | Vai trò |
|---|---|
| `controller/` (29 lớp) | Nhận request, gọi service, trả `ApiResponse` chuẩn |
| `service/` (31 lớp) | Nghiệp vụ chính — điểm đặt `@Transactional`, khóa biên (`@Lock` pessimistic) chống trùng yêu cầu |
| `repository/` | Spring Data JPA: derived query + `@Query` |
| `specification/` | JPA Specification cho tìm kiếm / lọc / phân trang động |
| `dto/` + `mapper/` | Request/response DTO và bộ ánh xạ entity ↔ DTO |
| `entity/` (21 lớp + enums) | JPA entity, quan hệ và kiểu enum lưu chuỗi |
| `exception/` | `AppException` + enum `ErrorCode` (96 mã) → ánh xạ HTTP status chuẩn |
| `security/` | Cấu hình Spring Security, filter JWT, handler 401/403 riêng |
| `scheduler/` (4 job) | BillingScheduler, ContractLifecycleScheduler, NotificationScheduler, PaymentReconciliationScheduler — chạy định kỳ: tạo hóa đơn, vòng đời hợp đồng, gửi thông báo, đối soát Sepay |
| `config/` | Mail, Cloudinary, Sepay, Jackson, thời gian múi giờ kinh doanh (`Asia/Ho_Chi_Minh`) |

## 3. Mô hình dữ liệu (21 entity)

| Nhóm | Entity |
|---|---|
| Tài khoản & xác thực | `User`, `Student`, `EmailVerification`, `RefreshToken` |
| Cơ sở vật chất | `Building`, `Room`, `Prices` |
| Nội trú & hợp đồng | `DormApplication`, `RoomAssignment`, `Contract`, `RenewalRequest`, `RoomTransferRequest`, `CheckoutRequest` |
| Tài chính | `Invoice`, `InvoiceDetail`, `Payment`, `SepayTransaction`, `MeterReading` |
| Vận hành | `MaintenanceRequest`, `Notification`, `NotificationReceiver` |

Ví dụ luồng nghiệp vụ chính: `DormApplication` (duyệt) → `RoomAssignment` (gán phòng) → `Contract` (ký, check-in) → `Invoice` + `MeterReading` (hóa đơn hàng tháng) → `Payment` (thanh toán, đối soát qua `SepayTransaction`) → `CheckoutRequest` (trả phòng).

## 4. Yêu cầu môi trường

- **JDK 21** (không cần cài Gradle — repo có sẵn Gradle Wrapper)
- **PostgreSQL 14+** — hoặc dùng Docker Compose ở mục 5 (khuyên dùng, image pgvector kèm sẵn)
- **Tài khoản Gmail** + App Password (để gửi OTP đăng ký / quên mật khẩu)

## 5. Chạy nhanh với Docker Compose

Cách nhanh nhất để "clone về là chạy" — dựng PostgreSQL (kèm pgvector) và ứng dụng bằng một lệnh:

```bash
# 1. Tạo file .env tại thư mục gốc backend (xem bảng biến ở mục 7)
# 2. Đặt file docker-compose.yml vào thư mục gốc backend, rồi:
docker compose up --build
```

Lần chạy đầu, compose đặt `SPRING_JPA_HIBERNATE_DDL_AUTO=update` để tự sinh schema; từ lần chạy sau nên bỏ dòng đó để quay về `validate` (giá trị mặc định trong `application.yaml` — đảm bảo schema luôn khớp entity).

Backend chạy tại `http://localhost:8080` — frontend trỏ `VITE_API_BASE_URL=http://localhost:8080/api/v1`.

## 6. Chạy thủ công

```bash
# 1. Tạo cơ sở dữ liệu
createdb dormhub          # hoặc: CREATE DATABASE dormhub;

# 2. Tạo file .env tại thư mục gốc backend (xem mục 7)

# 3. Lần đầu chạy: sinh schema bằng biến override, rồi khởi động
SPRING_JPA_HIBERNATE_DDL_AUTO=update ./gradlew bootRun
# từ lần sau chỉ cần:
./gradlew bootRun
```

Spring Boot đọc thêm biến từ file `.env` tại thư mục gốc (cấu hình `spring.config.import: optional:file:.env`). Chạy kiểm thử:

```bash
./gradlew test
```

## 7. Biến môi trường (`application.yaml`)

### Bắt buộc

| Biến | Giá trị ví dụ | Ý nghĩa |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/dormhub` | Chuỗi kết nối PostgreSQL |
| `DB_USERNAME` / `DB_PASSWORD` | `dormhub` / mật khẩu | Thông tin đăng nhập CSDL |
| `MAIL_USERNAME` | `xxx@gmail.com` | Gmail gửi OTP |
| `MAIL_APP_PASSWORD` | App Password 16 ký tự | Mật khẩu ứng dụng Gmail ([hướng dẫn](https://support.google.com/accounts/answer/185833)) |
| `DORMHUB_JWT_SECRET` | chuỗi ≥ 256 bit | Khóa ký JWT |
| `DORMHUB_SEPAY_API_KEY` | key từ Sepay | Xác thực API Sepay (chạy local: giá trị tùy ý) |
| `DORMHUB_SEPAY_WEBHOOK_SECRET` | chuỗi tùy ý | Xác thực webhook Sepay (chạy local: giá trị tùy ý) |

### Tùy chọn (đã có giá trị mặc định)

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `PORT` | `8080` | Cổng HTTP server |
| `DORMHUB_COOKIE_SECURE` | `false` | Cookie refresh chỉ qua HTTPS (bật khi deploy production) |
| `CLOUDINARY_CLOUD_NAME` / `CLOUDINARY_API_KEY` / `CLOUDINARY_API_SECRET` | rỗng | Upload ảnh báo cáo sự cố |
| `GROQ_API_KEY` | rỗng | Chatbot AI `/api/v1/ai` (không đặt thì tính năng AI tắt) |
| `GROQ_API_URL` / `GROQ_MODEL` | Groq / `openai/gpt-oss-120b` | Địa chỉ và model chatbot |
| `DORMHUB_PAYMENT_*` | xem `application.yaml` | Mã QR test, tiền tố mã tham chiếu `DH`, TTL thanh toán 15 phút |
| `DORMHUB_SEPAY_ACCOUNT_NUMBER` | rỗng | Số tài khoản đồng bộ giao dịch |

## 8. Luồng xác thực và tạo tài khoản đầu tiên

```mermaid
sequenceDiagram
    participant SV as Sinh viên
    participant BE as Backend
    participant GM as Gmail SMTP
    SV->>BE: POST /api/v1/auth/register
    BE->>GM: Gửi mã OTP qua email
    BE-->>SV: 201 — tạo tài khoản, chờ xác thực
    SV->>BE: POST /api/v1/auth/verify-email (email + OTP)
    BE-->>SV: 200 — kích hoạt tài khoản
    SV->>BE: POST /api/v1/auth/login
    BE-->>SV: Access token 15 phút + refresh token (HttpOnly cookie)
    SV->>BE: GET /api/v1/auth/me (kèm Bearer token)
    BE-->>SV: Thông tin tài khoản + vai trò
```
Dự án có sẵn **dữ liệu mẫu (seed)** tại `src/main/resources/static/DormHub_seed_data.sql` — chạy **sau** lần boot đầu tiên (khi Hibernate đã tạo đủ bảng). Script chạy lại được nhiều lần (TRUNCATE đầu file + setval cuối file, các cột và giá trị enum khớp theo entity thật):

```bash
psql "$DB_URL" -U "$DB_USERNAME" -f src/main/resources/static/DormHub_seed_data.sql
# hoặc mở file bằng DBeaver / pgAdmin và chạy trên database dormhub
```

Tài khoản demo (đăng nhập bằng email; mật khẩu đã xác minh bằng BCrypt):

| Vai trò | Email | Mật khẩu | Tình huống demo |
|---|---|---|---|
| MANAGER | `manager@dormhub.vn` | `Quanly@123` | Duyệt đơn, hóa đơn, 3 yêu cầu đang chờ xử lý |
| STUDENT | `bao@student.iuh.edu.vn` | `Sinhvien@123` | Ở A201, hóa đơn tháng 11 chưa trả |
| STUDENT | `minh@student.iuh.edu.vn` | `Sinhvien@123` | Ở A202, có yêu cầu trả phòng PENDING |
| STUDENT | `hung@student.iuh.edu.vn` | `Sinhvien@123` | Ở B101, có báo hỏng PENDING |
| STUDENT | `nhung@student.iuh.edu.vn` | `Sinhvien@123` | Ở B101, có yêu cầu chuyển phòng PENDING |
| STUDENT | `lan@student.iuh.edu.vn` | `Sinhvien@123` | Ở B101 |
| STUDENT | `mai@student.iuh.edu.vn` | `Sinhvien@123` | Chưa có phòng, đơn đăng ký PENDING |

Seed còn tạo 1 hồ sơ sinh viên **chưa có tài khoản** (Trần Văn Long, mã `23647315`) để demo luồng "MANAGER cấp tài khoản cho sinh viên" (`POST /manager/students/{studentId}/account`).

Không dùng seed? Tự tạo tài khoản qua API:

```bash
# 1. Đăng ký (role mặc định STUDENT) — OTP gửi qua email đã đăng ký
curl -X POST http://localhost:8080/api/v1/auth/register -H "Content-Type: application/json" \
  -d '{"username":"nguyenvana","fullName":"Nguyen Van A","email":"nguyenvana@example.com","password":"matkhau8chuso","phoneNumber":"0901234567","studentCode":"22123456"}'

# 2. Xác thực OTP từ email
curl -X POST http://localhost:8080/api/v1/auth/verify-email -H "Content-Type: application/json" \
  -d '{"email":"nguyenvana@example.com","otp":"123456"}'

# 3. Đăng nhập lấy access token
curl -X POST http://localhost:8080/api/v1/auth/login -H "Content-Type: application/json" \
  -d '{"email":"nguyenvana@example.com","password":"matkhau8chuso"}'
```

Tài khoản quản lý: đăng ký như trên rồi thăng cấp trực tiếp trong CSDL (role lưu dạng chuỗi):

```sql
UPDATE users SET role = 'MANAGER' WHERE email = 'nguyenvana@example.com';
```

## 9. Tổng quan API (prefix chung `/api/v1`)

### Xác thực — `/auth`

| Method | Đường dẫn | Mô tả |
|---|---|---|
| POST | `/auth/register` | Đăng ký tài khoản sinh viên (gửi OTP) |
| POST | `/auth/verify-email` | Xác thực OTP kích hoạt tài khoản |
| POST | `/auth/resend-otp` | Gửi lại OTP |
| POST | `/auth/login` | Đăng nhập, trả access token + refresh cookie |
| POST | `/auth/refresh` | Làm mới access token |
| GET | `/auth/me` | Thông tin tài khoản hiện tại |
| GET | `/auth/csrf` | Lấy CSRF token cho các request cần thiết |
| POST | `/auth/forgot-password` / `/auth/reset-password` | Quên mật khẩu qua OTP |
| POST | `/auth/change-password` | Đổi mật khẩu |
| POST | `/auth/logout` | Đăng xuất, thu hồi refresh token |

### Quản lý (MANAGER) — cơ sở & cư dân

| Method | Đường dẫn | Mô tả |
|---|---|---|
| GET/POST/PUT/DELETE | `/manager/buildings`, `/manager/buildings/{id}` | CRUD tòa nhà |
| GET/POST/PUT/DELETE | `/manager/rooms`, `/manager/rooms/available`, `/manager/rooms/{id}`, `/manager/rooms/{id}/status` | CRUD phòng, đổi trạng thái |
| GET | `/manager/students`, `/manager/students/{studentId}` | Danh sách & chi tiết cư dân |
| PATCH | `/manager/students/{studentId}/status` | Khóa / mở tài khoản sinh viên |
| POST | `/manager/students/{studentId}/account` | Tạo tài khoản cho sinh viên |
| GET | `/manager/dashboard` | Số liệu tổng hợp |
| GET | `/manager/room-assignments`, `/manager/room-assignments/{id}` | Danh sách gán phòng |
| GET/PATCH | `/manager/dorm-applications`, `/{id}`, `/{id}/review` | Duyệt đơn đăng ký nội trú |
| POST | `/manager/contracts/{contractId}/check-in`, `/check-out` | Ghi nhận check-in / check-out |

### Quản lý (MANAGER) — yêu cầu & tài chính

| Method | Đường dẫn | Mô tả |
|---|---|---|
| GET/PATCH/POST | `/manager/checkout-requests`, `/{id}`, `/{id}/review`, `/{id}/cancel`, `/{id}/complete` | Duyệt và hoàn tất trả phòng |
| GET/PATCH | `/manager/renewal-requests`, `/{id}`, `/{id}/review` | Duyệt gia hạn hợp đồng |
| GET/PATCH | `/manager/room-transfer-requests`, `/{transferId}`, `/{transferId}/review` | Duyệt chuyển phòng |
| GET/PATCH | `/manager/maintenance`, `/{maintenanceId}`, `/{maintenanceId}/status` | Xử lý báo cáo sự cố |
| POST/GET | `/invoices`, `/invoices/{id}` | Tạo và tra cứu hóa đơn |
| POST | `/room-monthly-charges` | Tính chi phí điện nước hàng tháng theo chỉ số đồng hồ |
| GET/POST | `/manager/payments`, `/manager/sepay-transactions`, `/{id}/retry`, `/{id}/review` | Tra cứu thanh toán, đồng bộ & xử lý giao dịch Sepay |
| POST | `/notifications/send-to-students` | Gửi thông báo cho sinh viên |
| GET | `/notifications/manager-history`, `/manager-history/{id}` | Lịch sử gửi thông báo |

### Sinh viên (STUDENT)

| Method | Đường dẫn | Mô tả |
|---|---|---|
| GET/PATCH | `/student/profile` | Xem / cập nhật hồ sơ |
| GET | `/student/overview` | Trang tổng quan của sinh viên |
| GET | `/student/rooms-available`, `/{id}`, `/{id}/contract-draft` | Xem phòng trống + bản nháp hợp đồng |
| POST/GET/PATCH | `/student/dorm-applications`, `/{id}`, `/{id}/room`, `/{id}/cancel` | Gửi và quản lý đơn đăng ký nội trú |
| GET | `/student/contracts`, `/{id}`, `/{id}/check-in-plan` | Hợp đồng của tôi, kế hoạch check-in |
| POST | `/student/contracts/{contractId}/confirm-check-in-date` | Xác nhận ngày check-in |
| POST | `/student/contracts/{contractId}/renewal-requests` | Gửi yêu cầu gia hạn |
| GET/PATCH | `/student/renewal-requests`, `/{renewalRequestId}`, `/{renewalRequestId}/cancel` | Quản lý yêu cầu gia hạn |
| POST/GET/PATCH | `/student/room-transfer-requests`, `/{transferId}`, `/{transferId}/cancel` | Gửi và quản lý yêu cầu chuyển phòng |
| POST/GET/PATCH | `/student/checkout-requests`, `/{checkoutRequestId}`, `/{checkoutRequestId}/cancel` | Gửi và quản lý yêu cầu trả phòng |
| POST/GET/PATCH | `/student/maintenance`, `/{maintenanceId}` | Báo cáo và theo dõi sự cố |
| GET | `/student/room-assignments`, `/{id}`, `/student/roommates` | Phòng đang ở và bạn cùng phòng |
| GET | `/student/invoices`, `/{invoiceId}` | Hóa đơn của tôi |
| POST/GET | `/student/invoices/{invoiceId}/payments`, `/student/payments`, `/student/payments/{paymentId}`, `/student/payments/sync` | Tạo thanh toán QR, tra cứu, đồng bộ giao dịch |
| GET/PATCH | `/notifications`, `/notifications/unread-count`, `/{id}/read`, `/notifications/read-all` | Thông báo của sinh viên |
| POST | `/ai` | Chatbot hỏi đáp |
| POST | `/upload` | Upload ảnh (Cloudinary) |

### Khách (không cần đăng nhập) & webhook

| Method | Đường dẫn | Mô tả |
|---|---|---|
| GET | `/rooms/available`, `/rooms/{id}` | Tra cứu phòng trống công khai |
| POST | `/payments/webhooks/sepay` | Webhook giao dịch ngân hàng (Sepay) |

## 10. Xử lý lỗi chuẩn

Mọi lỗi đi qua `@RestControllerAdvice` + enum `ErrorCode` (96 mã nghiệp vụ) — mỗi mã gắn sẵn `HttpStatus` và thông điệp tiếng Việt. Ví dụ ánh xạ tiêu biểu:

| HTTP | Mã lỗi ví dụ | Tình huống |
|---|---|---|
| 400 | `VALIDATION_ERROR`, `OLD_PASSWORD_INCORRECT`, `RENEWAL_END_DATE_INVALID` | Sai định dạng, dữ liệu đầu vào không hợp lệ |
| 401 | `UNAUTHORIZED`, `INVALID_CREDENTIALS`, `REFRESH_TOKEN_INVALID` | Chưa đăng nhập, sai email/mật khẩu |
| 403 | `ACCESS_DENIED`, `ACCOUNT_NOT_ACTIVE` | Sai quyền (STUDENT gọi API của MANAGER) |
| 404 | `USER_NOT_FOUND`, `DORM_APPLICATION_NOT_FOUND`, `STUDENT_NOT_FOUND` | Tài nguyên không tồn tại |
| 409 | `EMAIL_ALREADY_EXISTS`, `ROOM_FULL`, `RENEWAL_ALREADY_PENDING`, `CONTRACT_ALREADY_EXISTS` | Trùng lặp, phòng hết chỗ, yêu cầu đang chờ duyệt |

## 11. Đóng gói Docker

`Dockerfile` build 2 stage (Temurin 21): `./gradlew bootJar -x test` → chạy `java -jar app.jar`, mở cổng 8080. Build thủ công:

```bash
docker build -t dormhub-backend .
docker run --env-file .env -p 8080:8080 dormhub-backend
```

## 12. Kiểm thử

Thư viện đã cấu hình sẵn: `spring-boot-starter-test`, `spring-security-test` (JUnit 5, Mockito, MockMvc).

```bash
./gradlew test
```

Tài liệu kiểm thử nội bộ trong `docs/`: `SCHEDULER_TESTING.md`, `SCHEDULER_TEST_REPORT.md`, `UTILITY_BILLING_TEST_REPORT.md` (kịch bản và kết quả kiểm thử scheduler hóa đơn và tính điện nước).


Đồ án môn học **Lập trình WWW (Java)**.
