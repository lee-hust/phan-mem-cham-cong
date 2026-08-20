-- =====================================================================
-- V7: Gỡ tham số runner mô phỏng khỏi sys.config
--
-- V6 seed tám dòng cấu hình nhóm SIMULATION vào sys.config, nhưng không
-- một dòng mã nào đọc chúng — nguồn duy nhất có hiệu lực là nhánh
-- app.simulation.* trong application.yml. Để cấu hình ở hai nơi thì sớm
-- muộn hai nơi sẽ lệch nhau, và không ai biết nơi nào đang có tác dụng.
--
-- Vì sao là V7 chứ không sửa thẳng V6: V6 đã chạy trên database, sửa nội
-- dung nó sẽ làm lệch checksum và Flyway chặn khởi động ứng dụng. Migration
-- đã áp dụng là bất biến — muốn đổi thì thêm file mới. Xem MIGRATION-PLAN.md
-- mục 6.3.
-- =====================================================================

DELETE FROM sys.config WHERE group_name = 'SIMULATION';
