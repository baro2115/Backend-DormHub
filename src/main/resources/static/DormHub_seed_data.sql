-- ============================================================================
-- DORMHUB - DỮ LIỆU MẪU (SEED DATA) - PostgreSQL
-- Phiên bản: 05/11/2026 · bản sửa v2 · khớp schema backend theo entity thật
--
-- CÁCH DÙNG:
--   1) Chạy backend lần đầu để Hibernate tự tạo bảng (SPRING_JPA_HIBERNATE_DDL_AUTO=update)
--   2) Chạy file này bằng psql / DBeaver / pgAdmin trên cùng database:
--      psql "postgres://user:pass@localhost:5432/dormhub" -f DormHub_seed_data.sql
--
-- TÀI KHOẢN (đăng nhập bằng EMAIL, mật khẩu đã xác minh bằng BCrypt):
--   Quản lý   : manager@dormhub.vn    | Quanly@123
--   Sinh viên : bao@student.iuh.edu.vn   (A201)   | Sinhvien@123
--               minh@student.iuh.edu.vn  (A202)   | Sinhvien@123
--               hung@student.iuh.edu.vn  (B101)   | Sinhvien@123
--               nhung@student.iuh.edu.vn (B101)   | Sinhvien@123
--               lan@student.iuh.edu.vn   (B101)   | Sinhvien@123
--   Chưa có phòng: mai@student.iuh.edu.vn (đơn đăng ký PENDING) | Sinhvien@123
--
-- SINH VIÊN CHƯA CÓ TÀI KHOẢN (students.user_id NULL):
--   Trần Văn Long - student_code 23647315 - để demo luồng
--   "MANAGER cấp tài khoản" (POST /manager/students/{studentId}/account).
--
-- Script chạy lại được nhiều lần (TRUNCATE đầu file + setval cuối file).
-- Quan hệ student ↔ user là 1-1 tùy chọn (Student.user nullable):
--   một student có thể CHƯA có user (chưa cấp tài khoản).
-- ============================================================================

BEGIN;

-- ---------------------------------------------------------------------------
-- 0) Dọn dữ liệu cũ để chạy lại an toàn
--    (bao gồm cả bảng phụ sinh token/OTP/giao dịch/giá điện nước)
-- ---------------------------------------------------------------------------
TRUNCATE TABLE notification_receivers, notifications, payments, invoice_details,
  invoices, room_transfer_requests, renewal_requests, checkout_requests,
  maintenance_requests, room_assignments, contracts, dorm_applications,
  rooms, buildings, students, users, prices,
  meter_readings, sepay_transactions, email_verifications, refresh_tokens
  RESTART IDENTITY CASCADE;

-- ---------------------------------------------------------------------------
-- 1) TÀI KHOẢN (users) - mật khẩu BCrypt (đã xác minh bằng bcrypt.checkpw)
--    Quanly@123   -> $2b$10$0rdqEYGTer/B2kKW8yc7q.IIT.sjfT418ozeFsKzLtZgjeT02b4le
--    Sinhvien@123 -> $2b$10$604tEn93fwjc/hgq1RGXBuEMIOTA1gnXbu96P3hPWo0CYgKmlyT8i
-- ---------------------------------------------------------------------------
INSERT INTO users (id, username, email, password_hash, full_name, phone, role, status, created_at, updated_at) VALUES
  (1, 'manager', 'manager@dormhub.vn',        '$2b$10$0rdqEYGTer/B2kKW8yc7q.IIT.sjfT418ozeFsKzLtZgjeT02b4le', 'Trần Minh Anh',   '0901111222', 'MANAGER', 'ACTIVE', '2026-06-01 08:00:00', '2026-06-01 08:00:00'),
  (2, 'baonv',   'bao@student.iuh.edu.vn',    '$2b$10$604tEn93fwjc/hgq1RGXBuEMIOTA1gnXbu96P3hPWo0CYgKmlyT8i', 'Nguyễn Văn Bảo',  '0903333444', 'STUDENT', 'ACTIVE', '2026-07-10 09:00:00', '2026-07-10 09:00:00'),
  (3, 'minhtq',  'minh@student.iuh.edu.vn',   '$2b$10$604tEn93fwjc/hgq1RGXBuEMIOTA1gnXbu96P3hPWo0CYgKmlyT8i', 'Trần Quốc Minh',  '0905555666', 'STUDENT', 'ACTIVE', '2026-07-10 09:10:00', '2026-07-10 09:10:00'),
  (4, 'hunglv',  'hung@student.iuh.edu.vn',   '$2b$10$604tEn93fwjc/hgq1RGXBuEMIOTA1gnXbu96P3hPWo0CYgKmlyT8i', 'Lê Văn Hùng',     '0907777888', 'STUDENT', 'ACTIVE', '2026-07-12 10:00:00', '2026-07-12 10:00:00'),
  (5, 'nhungph', 'nhung@student.iuh.edu.vn',  '$2b$10$604tEn93fwjc/hgq1RGXBuEMIOTA1gnXbu96P3hPWo0CYgKmlyT8i', 'Phạm Hồng Nhung', '0912222333', 'STUDENT', 'ACTIVE', '2026-07-12 10:30:00', '2026-07-12 10:30:00'),
  (6, 'landt',   'lan@student.iuh.edu.vn',    '$2b$10$604tEn93fwjc/hgq1RGXBuEMIOTA1gnXbu96P3hPWo0CYgKmlyT8i', 'Đỗ Thị Lan',      '0914444555', 'STUDENT', 'ACTIVE', '2026-07-15 11:00:00', '2026-07-15 11:00:00'),
  (7, 'maivn',   'mai@student.iuh.edu.vn',    '$2b$10$604tEn93fwjc/hgq1RGXBuEMIOTA1gnXbu96P3hPWo0CYgKmlyT8i', 'Vũ Ngọc Mai',     '0916666777', 'STUDENT', 'ACTIVE', '2026-11-04 14:00:00', '2026-11-04 14:00:00');

-- ---------------------------------------------------------------------------
-- 2) HỒ SƠ SINH VIÊN (students)
--    user_id khớp đúng người dùng tương ứng (1-1):
--      student 1 Nguyễn Văn Bảo  -> user 2 (bao)
--      student 2 Trần Quốc Minh  -> user 3 (minh)
--      student 3 Lê Văn Hùng     -> user 4 (hung)
--      student 4 Phạm Hồng Nhung -> user 5 (nhung)
--      student 5 Đỗ Thị Lan      -> user 6 (lan)
--      student 6 Vũ Ngọc Mai     -> user 7 (mai)
--    room_id = phòng hiện đang ở (khớp room_assignments CHECKED_IN bên dưới);
--      mai (đơn chờ duyệt) và Trần Văn Long (chưa có tài khoản) để NULL.
-- ---------------------------------------------------------------------------
INSERT INTO students (id, student_code, full_name, date_of_birth, gender, address, cic, room_id, user_id, created_at, updated_at) VALUES
  (1, '23647314', 'Nguyễn Văn Bảo',  '2005-03-15', 'MALE',   'Quảng Trị',               '079205001234', 1,    2,    '2026-07-10 09:00:00', '2026-07-10 09:00:00'),
  (2, '23648127', 'Trần Quốc Minh',  '2005-07-22', 'MALE',   'Thủ Dầu Một, Bình Dương', '079205005678', 2,    3,    '2026-07-10 09:10:00', '2026-07-10 09:10:00'),
  (3, '23649335', 'Lê Văn Hùng',     '2004-11-08', 'MALE',   'Tân An, Long An',         '079204009012', 4,    4,    '2026-07-12 10:00:00', '2026-07-12 10:00:00'),
  (4, '23650456', 'Phạm Hồng Nhung', '2005-01-30', 'FEMALE', 'Quận 7, TP. Hồ Chí Minh', '079205003456', 4,    5,    '2026-07-12 10:30:00', '2026-07-12 10:30:00'),
  (5, '23651789', 'Đỗ Thị Lan',      '2005-09-12', 'FEMALE', 'Mỹ Tho, Tiền Giang',      '079205007890', 4,    6,    '2026-07-15 11:00:00', '2026-07-15 11:00:00'),
  (6, '23652901', 'Vũ Ngọc Mai',     '2006-02-18', 'FEMALE', 'Bến Tre',                 '079206002345', NULL, 7,    '2026-11-04 14:00:00', '2026-11-04 14:00:00');

-- Sinh viên CHƯA có tài khoản (user_id NULL) - demo luồng manager cấp tài khoản.
-- Lưu ý: student_code và cic phải duy nhất (uk_students_cic) - không sao chép CIC của người khác.
INSERT INTO students (student_code, full_name, date_of_birth, gender, address, cic, room_id, user_id, created_at, updated_at) VALUES
  ('23647315', 'Trần Văn Long', '2005-06-20', 'MALE', 'Long An', '079204007777', NULL, NULL, '2026-11-20 09:00:00', '2026-11-20 09:00:00');

-- ---------------------------------------------------------------------------
-- 3) TÒA NHÀ (buildings)
-- ---------------------------------------------------------------------------
INSERT INTO buildings (id, building_code, name, address, total_floors, gender_restriction, description, created_at, updated_at) VALUES
  (1, 'A', 'Tòa A', 'Khu phía Đông, KTX Trường', 4, 'MALE',   'Tòa nhà dành cho sinh viên nam, gần sân thể thao.', '2026-06-01 08:00:00', '2026-06-01 08:00:00'),
  (2, 'B', 'Tòa B', 'Khu phía Tây, KTX Trường',  4, 'FEMALE', 'Tòa nhà dành cho sinh viên nữ, có phòng sinh hoạt chung.', '2026-06-01 08:00:00', '2026-06-01 08:00:00'),
  (3, 'C', 'Tòa C', 'Khu trung tâm, KTX Trường', 5, 'MALE',   'Tòa mới xây năm 2026, thang máy.', '2026-06-01 08:00:00', '2026-06-01 08:00:00');

-- ---------------------------------------------------------------------------
-- 4) PHÒNG (rooms)
--    current_occupancy khớp số sinh viên CHECKED_IN seed bên dưới
--    (A201=2, A202=1, B101=2, các phòng khác 0).
--    C101 để trạng thái MAINTENANCE để xem thử luồng "bảo trì".
-- ---------------------------------------------------------------------------
INSERT INTO rooms (id, room_number, floor, building_id, room_type, capacity, current_occupancy, price_per_month, status, electric_meter_number, water_meter_number, description, created_at, updated_at) VALUES
  (1, 'A201', 2, 1, 'QUAD',    4, 2, 800000, 'AVAILABLE',   'EM-A-201', 'WM-A-201', 'Phòng 4 người, có điều hòa, ban công.', '2026-06-01 08:00:00', '2026-06-01 08:00:00'),
  (2, 'A202', 2, 1, 'QUAD',    4, 1, 800000, 'AVAILABLE',   'EM-A-202', 'WM-A-202', 'Phòng 4 người, hướng Nam mát.', '2026-06-01 08:00:00', '2026-06-01 08:00:00'),
  (3, 'A203', 2, 1, 'QUAD',    4, 0, 800000, 'AVAILABLE',   'EM-A-203', 'WM-A-203', 'Phòng 4 người, cuối hành lang yên tĩnh.', '2026-06-01 08:00:00', '2026-06-01 08:00:00'),
  (4, 'B101', 1, 2, 'QUAD',    4, 2, 850000, 'AVAILABLE',   'EM-B-101', 'WM-B-101', 'Phòng 4 người nữ, gần phòng sinh hoạt chung.', '2026-06-01 08:00:00', '2026-06-01 08:00:00'),
  (5, 'B102', 1, 2, 'QUAD',    4, 0, 850000, 'AVAILABLE',   'EM-B-102', 'WM-B-102', 'Phòng 4 người nữ, cửa sổ hướng vườn.', '2026-06-01 08:00:00', '2026-06-01 08:00:00'),
  (6, 'C101', 1, 3, 'SIX_BED', 6, 0, 750000, 'MAINTENANCE', 'EM-C-101', 'WM-C-101', 'Phòng 6 người giá mềm, đang sửa đường ống nước.', '2026-06-01 08:00:00', '2026-11-01 08:00:00'),
  (7, 'C102', 1, 3, 'QUAD',    4, 0, 950000, 'AVAILABLE',   'EM-C-102', 'WM-C-102', 'Phòng 4 người mới, điều hòa inverter.', '2026-06-01 08:00:00', '2026-06-01 08:00:00');

-- ---------------------------------------------------------------------------
-- 5) ĐƠN ĐĂNG KÝ (dorm_applications)
-- ---------------------------------------------------------------------------
INSERT INTO dorm_applications (id, student_id, requested_room_id, request_date, status, note, review_note, processed_at, processed_by, created_at, updated_at) VALUES
  (1, 6, 5, '2026-11-04 14:05:00', 'PENDING',  'Em xin đăng ký phòng cho học kỳ II, đã đọc nội quy KTX.', NULL, NULL, NULL, '2026-11-04 14:05:00', '2026-11-04 14:05:00'),
  (2, 3, 2, '2026-08-04 09:00:00', 'APPROVED', 'Đăng ký năm học 2026-2027.', 'Đủ điều kiện, còn chỗ trống.', '2026-08-05 09:30:00', 1, '2026-08-04 09:00:00', '2026-08-05 09:30:00');

-- ---------------------------------------------------------------------------
-- 6) HỢP ĐỒNG (contracts) - 5 hợp đồng ACTIVE, cọc đã giữ (HELD)
--    Lưu ý: dorm_application chỉ nhận MỘT hợp đồng (OneToOne) - chỉ hợp đồng
--    sinh từ đơn đăng ký mới tham chiếu dorm_application_id.
-- ---------------------------------------------------------------------------
INSERT INTO contracts (contract_id, dorm_application_id, room_id, student_id, start_date, end_date, monthly_rent, deposit_amount, deposit_status, status, description, created_at, updated_at) VALUES
  (1, NULL, 1, 1, '2026-08-01 00:00:00', '2027-07-31 00:00:00', 800000, 1600000, 'HELD', 'ACTIVE', 'Hợp đồng lưu trú năm học 2026-2027 - phòng A201 (giường 1).', '2026-08-01 08:00:00', '2026-08-01 08:00:00'),
  (2, NULL, 1, 2, '2026-08-01 00:00:00', '2027-07-31 00:00:00', 800000, 1600000, 'HELD', 'ACTIVE', 'Hợp đồng lưu trú năm học 2026-2027 - phòng A201 (giường 2).', '2026-08-01 08:00:00', '2026-08-01 08:00:00'),
  (3, 2,    2, 3, '2026-08-06 00:00:00', '2027-07-31 00:00:00', 800000, 1600000, 'HELD', 'ACTIVE', 'Hợp đồng lưu trú năm học 2026-2027 - phòng A202.', '2026-08-05 10:00:00', '2026-08-06 08:00:00'),
  (4, NULL, 4, 4, '2026-08-01 00:00:00', '2027-07-31 00:00:00', 850000, 1700000, 'HELD', 'ACTIVE', 'Hợp đồng lưu trú năm học 2026-2027 - phòng B101 (giường 1).', '2026-08-01 08:00:00', '2026-08-01 08:00:00'),
  (5, NULL, 4, 5, '2026-08-01 00:00:00', '2027-07-31 00:00:00', 850000, 1700000, 'HELD', 'ACTIVE', 'Hợp đồng lưu trú năm học 2026-2027 - phòng B101 (giường 2).', '2026-08-01 08:00:00', '2026-08-01 08:00:00');

-- ---------------------------------------------------------------------------
-- 7) PHÂN PHÒNG (room_assignments) - trạng thái CHECKED_IN
-- ---------------------------------------------------------------------------
INSERT INTO room_assignments (assignment_id, student_id, contract_id, room_id, assigned_by, assigned_at, check_in_at, check_out_at, status) VALUES
  (1, 1, 1, 1, 1, '2026-08-01 08:10:00', '2026-08-01 10:00:00', NULL, 'CHECKED_IN'),
  (2, 2, 2, 1, 1, '2026-08-01 08:12:00', '2026-08-01 10:30:00', NULL, 'CHECKED_IN'),
  (3, 3, 3, 2, 1, '2026-08-06 08:00:00', '2026-08-06 14:00:00', NULL, 'CHECKED_IN'),
  (4, 4, 4, 4, 1, '2026-08-01 08:20:00', '2026-08-02 09:00:00', NULL, 'CHECKED_IN'),
  (5, 5, 5, 4, 1, '2026-08-01 08:25:00', '2026-08-02 10:00:00', NULL, 'CHECKED_IN');

-- ---------------------------------------------------------------------------
-- 8) HÓA ĐƠN (invoices) + CHI TIẾT (invoice_details)
--    Ràng buộc uk_invoices_room_month: mỗi phòng + tháng chỉ 1 hóa đơn.
--    invoice_type chỉ nhận UTILITY / ROOM_FEE (enum InvoiceType thật) -
--    hóa đơn đặt cọc ghi ROOM_FEE, phân biệt qua mô tả chi tiết.
--    billing_month lưu dạng DATE (ngày đầu tháng) theo YearMonthConverter.
-- ---------------------------------------------------------------------------
INSERT INTO invoices (invoice_id, invoice_type, room_id, contract_id, billing_month, issue_date, due_date, deposit_marker, status, total_amount) VALUES
  (1, 'ROOM_FEE', 1, 1, '2026-10-01', '2026-10-01 08:00:00', '2026-10-28 23:59:59', NULL, 'PAID',   800000),
  (2, 'ROOM_FEE', 1, 1, '2026-11-01', '2026-11-01 08:00:00', '2026-11-28 23:59:59', NULL, 'UNPAID', 800000),
  (3, 'ROOM_FEE', 2, 3, '2026-11-01', '2026-11-01 08:00:00', '2026-11-28 23:59:59', NULL, 'UNPAID', 800000),
  (4, 'ROOM_FEE', 4, 4, '2026-11-01', '2026-11-01 08:00:00', '2026-11-28 23:59:59', NULL, 'UNPAID', 850000),
  (5, 'ROOM_FEE', 2, 3, NULL,         '2026-08-05 10:00:00', '2026-08-12 23:59:59', NULL, 'PAID',   1600000);

INSERT INTO invoice_details (detail_id, invoice_id, item_type, description, quantity, unit_price, amount) VALUES
  (1, 1, 'ROOM', 'Tiền phòng A201 tháng 10/2026', 1, 800000, 800000),
  (2, 2, 'ROOM', 'Tiền phòng A201 tháng 11/2026', 1, 800000, 800000),
  (3, 3, 'ROOM', 'Tiền phòng A202 tháng 11/2026', 1, 800000, 800000),
  (4, 4, 'ROOM', 'Tiền phòng B101 tháng 11/2026', 1, 850000, 850000),
  (5, 5, 'ROOM', 'Tiền đặt cọc phòng A202',       1, 1600000, 1600000);

-- ---------------------------------------------------------------------------
-- 9) THANH TOÁN (payments) - 2 hóa đơn đã thanh toán thành công
--    created_at/updated_at/expires_at/paid_at là Instant -> cột timestamptz,
--    nên giữ mốc múi giờ +07 (khác các bảng dùng LocalDateTime không múi giờ).
-- ---------------------------------------------------------------------------
INSERT INTO payments (payment_id, invoice_id, payment_reference, expected_amount, status, method, receiving_bank_code, receiving_account_number, created_at, updated_at, expires_at, paid_at) VALUES
  (1, 1, 'DH2A7X9K3P1Q', 800000,  'SUCCESS', 'BANK_TRANSFER', 'MB', '0381000888888', '2026-10-20 09:00:00+07', '2026-10-20 09:05:00+07', '2026-10-20 09:15:00+07', '2026-10-20 09:05:00+07'),
  (2, 5, 'DH8Z4C6M2N8V', 1600000, 'SUCCESS', 'BANK_TRANSFER', 'MB', '0381000888888', '2026-08-05 11:00:00+07', '2026-08-05 11:06:00+07', '2026-08-05 11:15:00+07', '2026-08-05 11:06:00+07');

-- ---------------------------------------------------------------------------
-- 10) YÊU CẦU: TRẢ PHÒNG / GIA HẠN / CHUYỂN PHÒNG (manager sẽ thấy 3 hàng chờ)
-- ---------------------------------------------------------------------------
INSERT INTO checkout_requests (checkout_request_id, student_id, contract_id, request_date, checkout_date, status, reason, reviewed_by_user_id, processed_at, note) VALUES
  (1, 3, 3, '2026-11-03 15:00:00', '2026-12-31', 'PENDING', 'Em đi thực tập ở quê từ kỳ tới nên xin trả phòng.', NULL, NULL, NULL);

INSERT INTO renewal_requests (renewal_request_id, contract_id, requested_end_date, reason, status, requested_at, reviewed_by, reviewed_at, review_note) VALUES
  (1, 1, '2028-07-31 00:00:00', 'Em xin gia hạn ở thêm một năm học nữa.', 'PENDING', '2026-11-02 20:00:00', NULL, NULL, NULL);

INSERT INTO room_transfer_requests (transfer_id, student_id, current_assignment_id, preferred_room_id, reason, approved_room_id, status, requested_at, reviewed_by, reviewed_at) VALUES
  (1, 5, 5, 5, 'Muốn chuyển sang phòng tầng 1 ít người hơn (cùng giá).', NULL, 'PENDING', '2026-11-03 21:00:00', NULL, NULL);

-- ---------------------------------------------------------------------------
-- 11) BÁO HỎNG (maintenance_requests)
-- ---------------------------------------------------------------------------
INSERT INTO maintenance_requests (id, student_id, room_id, title, description, maintenance_status, priority, type, image_url, rejection_reason, created_at, updated_at) VALUES
  (1, 1, 1, 'Đèn bàn học không sáng', 'Đèn chập chờn, đôi lúc tắt hẳn khi bật công tắc.', 'IN_PROGRESS', 'HIGH',   'LIGHTING', NULL, NULL, '2026-11-01 19:00:00', '2026-11-02 08:30:00'),
  (2, 4, 4, 'Vòi nước tắm bị rỉ',      'Vòi nước rỉ liên tục dù đã khóa kín.',             'PENDING',     'MEDIUM', 'PLUMBING', NULL, NULL, '2026-11-03 20:00:00', '2026-11-03 20:00:00');

-- ---------------------------------------------------------------------------
-- 12) THÔNG BÁO (notifications + notification_receivers)
-- ---------------------------------------------------------------------------
INSERT INTO notifications (id, type, title, body, ref_id, created_at) VALUES
  (1, 'APPLICATION_SUBMITTED', 'Có đơn đăng ký mới chờ duyệt', 'Vũ Ngọc Mai vừa gửi đơn đăng ký phòng B102, hãy vào mục "Đơn đăng ký" để duyệt.', 1, '2026-11-04 14:06:00'),
  (2, 'INVOICE_CREATED', 'Hóa đơn tiền phòng tháng 11/2026', 'Hóa đơn tháng 11/2026 đã phát hành, hạn thanh toán là 28/11/2026.', 2, '2026-11-01 08:01:00'),
  (3, 'CONTRACT_EXPIRING', 'Hợp đồng sắp hết hạn', 'Hợp đồng phòng A201 của bạn hết hạn ngày 31/07/2027, bạn có thể tạo yêu cầu gia hạn.', 1, '2026-10-25 09:00:00'),
  (4, 'MAINTENANCE_STATUS_CHANGED', 'Báo hỏng đang được xử lý', 'Yêu cầu "Đèn bàn học không sáng" đã chuyển sang trạng thái đang xử lý.', 1, '2026-11-02 08:31:00');

INSERT INTO notification_receivers (id, notification_id, user_id, is_read, read_at) VALUES
  (1, 1, 1, FALSE, NULL),
  (2, 2, 2, FALSE, NULL),
  (3, 2, 3, FALSE, NULL),
  (4, 2, 4, FALSE, NULL),
  (5, 2, 5, FALSE, NULL),
  (6, 3, 2, TRUE,  '2026-10-26 08:00:00'),
  (7, 4, 2, FALSE, NULL),
  (8, 2, 6, FALSE, NULL);

-- ---------------------------------------------------------------------------
-- 13) BẢNG GIÁ ĐƠN VỊ (prices) - phục vụ tính tiền điện nước
--     PriceType thật gồm ELECTRICITY và WATER.
-- ---------------------------------------------------------------------------
INSERT INTO prices (prices_id, type, unit_price, effective_from, created_at, created_by, note) VALUES
  ('PRC-ELEC-2026',  'ELECTRICITY', 3500,  '2026-01-01', '2026-01-01 08:00:00', 'manager', 'Giá điện KTX năm 2026'),
  ('PRC-WATER-2026', 'WATER',       18000, '2026-01-01', '2026-01-01 08:00:00', 'manager', 'Giá nước KTX năm 2026');

-- ---------------------------------------------------------------------------
-- 14) Đồng bộ sequence sau khi chèn ID tường minh
--     (chèn ID tường minh không tăng sequence - phải setval lại, dùng MAX(id))
-- ---------------------------------------------------------------------------
SELECT setval('users_id_seq',                        (SELECT COALESCE(MAX(id), 1)                FROM users));
SELECT setval('students_id_seq',                     (SELECT COALESCE(MAX(id), 1)                FROM students));
SELECT setval('buildings_id_seq',                    (SELECT COALESCE(MAX(id), 1)                FROM buildings));
SELECT setval('rooms_id_seq',                        (SELECT COALESCE(MAX(id), 1)                FROM rooms));
SELECT setval('dorm_applications_id_seq',            (SELECT COALESCE(MAX(id), 1)                FROM dorm_applications));
SELECT setval('contracts_contract_id_seq',           (SELECT COALESCE(MAX(contract_id), 1)       FROM contracts));
SELECT setval('room_assignments_assignment_id_seq',  (SELECT COALESCE(MAX(assignment_id), 1)     FROM room_assignments));
SELECT setval('invoices_invoice_id_seq',             (SELECT COALESCE(MAX(invoice_id), 1)        FROM invoices));
SELECT setval('invoice_details_detail_id_seq',       (SELECT COALESCE(MAX(detail_id), 1)         FROM invoice_details));
SELECT setval('payments_payment_id_seq',             (SELECT COALESCE(MAX(payment_id), 1)        FROM payments));
SELECT setval('checkout_requests_checkout_request_id_seq', (SELECT COALESCE(MAX(checkout_request_id), 1) FROM checkout_requests));
SELECT setval('renewal_requests_renewal_request_id_seq',   (SELECT COALESCE(MAX(renewal_request_id), 1)  FROM renewal_requests));
SELECT setval('room_transfer_requests_transfer_id_seq',    (SELECT COALESCE(MAX(transfer_id), 1)         FROM room_transfer_requests));
SELECT setval('maintenance_requests_id_seq',         (SELECT COALESCE(MAX(id), 1)                FROM maintenance_requests));
SELECT setval('notifications_id_seq',                (SELECT COALESCE(MAX(id), 1)                FROM notifications));
SELECT setval('notification_receivers_id_seq',       (SELECT COALESCE(MAX(id), 1)                FROM notification_receivers));

COMMIT;

-- ============================================================================
-- KIỂM TRA SAU KHI IMPORT (chạy tay nếu muốn):
--   SELECT COUNT(*) FROM users;      -- 7
--   SELECT COUNT(*) FROM students;   -- 7 (6 có user, 1 chưa có user)
--   SELECT s.id, s.full_name, u.email, u.role
--     FROM students s LEFT JOIN users u ON u.id = s.user_id;  -- bảo -> bao@..., Long -> NULL
--   SELECT room_number, current_occupancy FROM rooms;        -- A201=2, A202=1, B101=2
--   SELECT contract_id, status, deposit_status FROM contracts;
--   SELECT status, COUNT(*) FROM dorm_applications GROUP BY status;
-- ============================================================================
