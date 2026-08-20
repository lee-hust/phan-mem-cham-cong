-- =====================================================================
-- V5: Tài khoản quản trị đầu tiên, để đăng nhập được ngay sau khi cài đặt.
--
-- Tài khoản: admin
-- Mật khẩu : Admin@123      <-- ĐỔI NGAY sau lần đăng nhập đầu tiên
--
-- Chuỗi băm dưới đây là BCrypt cost 12, khớp với BCryptPasswordEncoder(12)
-- khai báo trong SecurityConfig. Băm sẵn (không dùng pgcrypto crypt()) để
-- migration không phụ thuộc vào schema cài extension và luôn cho kết quả
-- giống nhau trên mọi môi trường.
--
-- must_change_password = TRUE: API đăng nhập trả về cờ này cho phía client
-- bắt buộc đổi mật khẩu, không chặn đăng nhập.
-- =====================================================================

INSERT INTO sys.app_user (username, password_hash, display_name, status, must_change_password)
VALUES ('admin',
        '$2a$12$nrYRyjI6Zjw1SAU4ngNAh.wF7o.rto08z023M0DPCpxoOjPsWfuxS',
        'Quản trị hệ thống',
        'ACTIVE',
        TRUE)
ON CONFLICT (username) DO NOTHING;

-- Gán vai trò ROLE_ADMIN (đã được tạo ở V4).
INSERT INTO sys.user_role (user_id, role_id)
SELECT u.id, r.id
FROM sys.app_user u
CROSS JOIN sys.role r
WHERE u.username = 'admin' AND r.code = 'ROLE_ADMIN'
ON CONFLICT DO NOTHING;
