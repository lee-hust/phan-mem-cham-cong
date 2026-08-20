-- =====================================================================
-- Chạy file này trong DBeaver trên database "chamcong" TRƯỚC khi start backend.
-- Nó cho biết database đang ở trạng thái nào để chọn cấu hình Flyway đúng.
-- =====================================================================

-- 1) Số bảng đang có ở từng schema.
--    Kỳ vọng khi đã chạy đủ V1->V4: sys 10, org 9, att 30, pay 9 (tổng 58 bảng + 2 view).
--    Nếu KHÔNG có dòng nào  -> database còn trống, để Flyway tự chạy:
--       đặt biến môi trường FLYWAY_BASELINE_VERSION=0 khi chạy lần đầu.
--    Nếu có đủ bảng        -> giữ mặc định (baseline-version=4), Flyway sẽ không chạy lại.
SELECT table_schema, count(*) AS so_bang
FROM information_schema.tables
WHERE table_schema IN ('sys','org','att','pay') AND table_type = 'BASE TABLE'
GROUP BY 1 ORDER BY 1;

-- 2) Flyway đã từng chạy trên database này chưa?
SELECT to_regclass('sys.flyway_schema_history') AS bang_lich_su_flyway;

-- 3) Nếu bảng lịch sử đã có, xem các version đã áp dụng.
-- SELECT installed_rank, version, description, success FROM sys.flyway_schema_history ORDER BY installed_rank;

-- 4) Extension bắt buộc (V1 cần pgcrypto và btree_gist).
SELECT extname FROM pg_extension WHERE extname IN ('pgcrypto','btree_gist');

-- 5) Dữ liệu danh mục của V4 đã nạp chưa (kỳ vọng có công ty id=1).
-- SELECT id, code, name FROM org.company;
