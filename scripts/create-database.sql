-- Chạy trên database "postgres" (không phải "chamcong") nếu database chưa tồn tại.
CREATE DATABASE chamcong WITH ENCODING 'UTF8' TEMPLATE template0;
-- Sau đó kết nối vào database chamcong rồi khởi động backend;
-- Flyway sẽ tự tạo schema sys/org/att/pay và chạy V1 -> V4.
