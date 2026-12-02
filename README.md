# DormHub Backend

Source đối chiếu ngày 30/11/2026. Hệ thống quản lý ký túc xá cho STUDENT/MANAGER: hồ sơ, phòng/tòa nhà, đăng ký/duyệt, hợp đồng/cọc, lịch/Check-in, cư trú, hóa đơn/SePay, báo hỏng, gia hạn/chuyển/trả, thông báo, Dashboard và Scheduler.

## Công nghệ, kiến trúc và môi trường

Java toolchain **21**, Spring Boot **3.5.5**, Gradle Wrapper **9.5.1**, PostgreSQL; MVC, Security, Data JPA, Jakarta Validation, Lombok; JWT HttpOnly Cookie, refresh rotation, BCrypt, CSRF. PDFBox 3.0.8/NotoSans, Cloudinary, SMTP, SePay, Groq. Build khai báo Spring AI/Ollama/pgvector, nhưng AiChatService thực gọi Groq: không tự khẳng định phải cài Ollama để dùng AI này.

Luồng: React → Security filter → Controller/Request DTO → Service/transaction → Repository/JPA → PostgreSQL → Mapper/Response DTO/ApiResponse. Scheduler gọi Service trực tiếp.

- src/main/java/com/dormhub/controller: HTTP; service: nghiệp vụ; repository: query/khóa.
- entity và entity/enums: bảng, quan hệ, trạng thái; dto/request, dto/response, mapper: contract dữ liệu.
- config, security: DI/cấu hình/JWT/BCrypt/webhook; exception: ErrorCode/handler.
- scheduler: billing/lifecycle/notification/reconciliation. TokenCleanupTask nằm ở service.
- src/main/resources: application.yaml, application-scheduler-test.yml, fonts.
- src/test: baseline BeApplicationTests (2 method) và bộ handoff mới: 71 Unit +29 Controller cases, 100 PASS; xem test report.

JDK 21 phải có để đáp ứng toolchain. Lần audit launcher là JDK 25, target/toolchain vẫn 21. Web đã build bằng Node **24.12.0**, Vite 8.2.1. Báo cáo DB lịch sử dùng PostgreSQL **18.6**; chưa chứng nhận các phiên bản hoặc schema trên máy mới. Dùng Wrapper và lockfile, không nâng phiên bản để khắc phục tạm.

## Khởi tạo PostgreSQL

Hibernate dùng **ddl-auto=validate**, không tự tạo schema. Bộ [database/bootstrap](../database/bootstrap/README.md) đã có schema export thật, seed giả và verify SELECT, nghiệm thu trên PostgreSQL18.6. Không đổi create/update hoặc sửa Entity để lách lỗi.

Đã export schema-only từ dormhub_demo_seed bằng pg_dump chỉ đọc. Tạo DB riêng có prefix dormhub_handoff_demo → 01_schema.sql →02_seed_demo.sql →03_verify.sql; schema guard từ chối DB không đúng prefix hoặc public đã có bảng. Đã nghiệm thu trên dormhub_handoff_demo và dormhub_handoff_demo_restore, không import nguồn hoặc copy dữ liệu cá nhân.

## Biến môi trường

application.yaml đọc .env properties tại working directory Backend hoặc biến môi trường process. Tự điền giá trị qua môi trường riêng; không đưa secret vào README/Collection hoặc history command. Tên và giá trị minh họa:

```dotenv
DB_URL=jdbc:postgresql://localhost:5432/dormhub_handoff_demo
DB_USERNAME=<database-user>
DB_PASSWORD=<local-secret>
DORMHUB_JWT_SECRET=<Base64-chuan-cua-it-nhat-32-byte-ngau-nhien>
DORMHUB_COOKIE_SECURE=false
MAIL_USERNAME=<smtp-account>
MAIL_APP_PASSWORD=<smtp-app-password>
DORMHUB_SEPAY_API_KEY=<webhook-test-key>
DORMHUB_SEPAY_WEBHOOK_SECRET=<legacy-test-hmac-secret>
```

JwtService dùng Decoders.BASE64, do đó secret phải là Base64 chuẩn, không Base64URL chứa _ hoặc -. Khi tự tạo dùng ít nhất32 byte ngẫu nhiên và không công khai giá trị. Placeholder không phải cấu hình chạy được. Với HTTPS phải cấu hình Secure phù hợp; access/refresh hiện SameSite=Lax, Web/API khác site cần kiểm cookie riêng.

| Nhóm | Cấu hình thực |
|---|---|
| Email | MAIL_USERNAME/MAIL_APP_PASSWORD; Gmail SMTP 587 STARTTLS; chỉ xác nhận gửi được sau thử môi trường được phép |
| Cloudinary | CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY, CLOUDINARY_API_SECRET; ảnh tối đa 10 MB |
| SePay | DORMHUB_SEPAY_API_KEY/WEBHOOK_SECRET; DORMHUB_SEPAY_ACCOUNT_NUMBER; dormhub.sepay.transactions.enabled/url, mặc định enabled=true |
| QR | DORMHUB_PAYMENT_TEST_BANK_CODE/TEST_ACCOUNT_NUMBER, REFERENCE_PREFIX/REFERENCE_SUFFIX_LENGTH/REFERENCE_CHARACTER_TYPE, TTL_MINUTES, QR_TEMPLATE (đều có tiền tố DORMHUB_PAYMENT_) |
| AI | GROQ_API_KEY, GROQ_MODEL, GROQ_API_URL; Backend gọi nhà cung cấp, không đặt key vào VITE_* |
| CORS | dormhub.cors.allowed-origins; defaults có localhost:5173/:3000; phải khớp origin Web |
| Port | PORT, mặc định 8080 |

Login Student có đối soát SePay nền. Không coi login chắc chắn không gọi bên ngoài.

## Chạy trên Windows PowerShell

Tại Backend-DormHub, sau khi schema/env đúng và có quyền dùng môi trường:

```powershell
.\gradlew.bat --version
.\gradlew.bat compileJava
.\gradlew.bat bootRun
```

API thường: http://localhost:8080/api/v1. Dừng Ctrl+C tại process mình mở. Startup Billing có thể lập bù khi ACCEPTING_TRAFFIC, các Scheduler có thể cập nhật/xóa dữ liệu; không khởi động thử trên DB chính.

Với datasource demo riêng đã xác minh, có thể dùng:

```powershell
.\gradlew.bat bootRun --args="--spring.profiles.active=api-docs,scheduler-test --spring.datasource.url=jdbc:postgresql://localhost:5432/dormhub_handoff_demo --server.address=127.0.0.1 --server.port=18089 --dormhub.sepay.transactions.enabled=false --spring.mail.host=127.0.0.1 --spring.mail.port=9 --groq.api-url=http://127.0.0.1:9 --groq.api-key= --cloudinary.cloud-name= --cloudinary.api-key= --cloudinary.api-secret="
```

Profile tắt 11 cron và hai startup flags, **không tự cô lập datasource**. Lệnh cô lập tích hợp khiến các API gửi mail/upload/AI không hoạt động bình thường; không dùng tài khoản/dịch vụ thật. Các biến bắt buộc của ứng dụng vẫn phải được cung cấp. Xem docs/SCHEDULER_TESTING.md trước bật job.

## Tài khoản và test

Bộ seed có Manager và9 Student giả cho các trạng thái chính. Danh sách/email và cách nhận password demo riêng ở [Bootstrap README](../database/bootstrap/README.md). Login cả hai role đã được Postman xác nhận trên DB riêng; không dùng credential/báo cáo lịch sử của DB nguồn.

AuthService.register tạo PENDING_VERIFICATION, không tự gửi OTP; StudentService.createAccount cho hồ sơ có sẵn tạo ACTIVE. Đây là hai đường khác nhau cần chốt trước demo.

```powershell
.\gradlew.bat compileJava compileTestJava -x test
```

Bộ test mới không khởi động JPA/DB/SMTP: chạy đúng filter để tránh hai SpringBootTest baseline dùng môi trường mặc định. Build được chạy riêng sau test:

```powershell
.\gradlew.bat test --tests "com.dormhub.handoff.*"
.\gradlew.bat build -x test
```

Kết quả mới: 100 PASS,0 FAIL,0 SKIPPED trong10 suite (71 Unit/29 Controller), giữ SecurityFilterChain, không DB hay tích hợp ngoài. Hai @SpringBootTest baseline không được chọn chạy, không tính là SKIPPED. CompileTestJava không phải test PASS. [Phạm vi test](../docs/handoff/AUTOMATED_TEST_PLAN.md) và [evidence](../docs/handoff/evidence/junit-summary.json). Concurrency/locking PostgreSQL vẫn hoãn.

## Postman, Swagger và tài liệu

[Collection](../docs/postman/DormHub.postman_collection.json), [Environment](../docs/postman/DormHub_Local.postman_environment.json), [hướng dẫn import](../docs/postman/README.md). Cookie jar quản lý HttpOnly; không Bearer. Mặc định ba flag gửi request/mutation/external đều false; không Run All trên DB chính.

Swagger **đã triển khai**, mặc định tắt; profile api-docs bật GET docs, không đổi cookie/CSRF nghiệp vụ. Chạy lệnh demo ở trên rồi mở http://127.0.0.1:18089/swagger-ui.html hoặc /v3/api-docs. [Hướng dẫn và snapshot116 operation](../docs/openapi/README.md). HTTP200 đã kiểm khi bật; khi tắt, unauth401 và Manager404. Process nghiệm thu đã dừng, cần tự khởi động để dùng.

## Lỗi thường gặp và giới hạn

- Missing table/column/constraint: schema chưa khớp validate, không tự thêm cột. Transfer cần constraint chấp nhận COMPLETED và lịch sử hợp lệ.
- Thiếu toolchain: cấu hình JDK 21, không nâng target.
- 401: cookie/expiry/ACTIVE; 403: phân biệt role/owner/CSRF qua bằng chứng, không tắt bảo mật.
- Cookie không gửi: host/Path/Secure/HTTPS/SameSite/CORS; localhost khác 127.0.0.1.
- OTP không đến: SMTP/app password, hạn/resend; không log OTP.
- QR lỗi: kiểm invoice quyền/trạng thái và cấu hình ngân hàng, không tự đánh PAID.
- Utility chưa tạo: CONFIRMED, kỳ đã kết thúc, chỉ số/giá snapshot hợp lệ, có cư trú trong kỳ.

Giới hạn audit chưa sửa: resetPassword chưa revoke refresh; auth CSRF exemption rộng; cookie cross-site; AI HTML chưa sanitize; Utility reminder bỏ invoice.contract null; PDF động chưa bất biến lịch sử; test nghiệp vụ còn thiếu. [Báo cáo audit](../docs/final-review/AUDIT_REPORT.md), [hồ sơ bàn giao](../docs/handoff/README.md), [học source](../docs/defense-study/01_PROJECT_OVERVIEW.md). Không coi compile/build hoặc báo cáo cũ là E2E mới đã PASS.

