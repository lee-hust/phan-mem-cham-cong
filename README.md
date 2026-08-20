# Phần mềm chấm công

Hệ thống chấm công – tính công – tính lương cho ~2.000 nhân viên.
Java 21 · Spring Boot 3.5 · PostgreSQL 16 · IntelliJ IDEA 2026.2.1

## Trạng thái triển khai

| Phần | Trạng thái |
|---|---|
| Schema database 4 lớp + dữ liệu danh mục | ✅ xong, đã chạy thử trên PostgreSQL 16 |
| Engine tính công (`DailyCalculator`) | ✅ xong, 24 ca kiểm thử đều pass |
| Thuế TNCN, bảo hiểm, quỹ phép năm, geofence | ✅ xong, đã kiểm chứng số liệu |
| Skeleton Spring Boot, bảo mật JWT, phân quyền theo phạm vi dữ liệu | ✅ xong |
| Entity JPA cho 4 schema + repository | ✅ xong |
| API: đăng nhập, nhân viên, tra cứu & tính lại bảng công | ✅ xong |
| Thu thập dữ liệu chấm công (thiết bị, mobile, Excel) | ⬜ chưa làm |
| Đơn từ và luồng duyệt | ⬜ mới có entity, chưa có service |
| Kỳ công, chốt kỳ, tổng hợp tháng | ⬜ chưa làm |
| Tính lương và phiếu lương | ⬜ mới có calculator thuần, chưa nối DB |
| Batch job theo lịch | ⬜ chưa làm |

## Nội dung repo

Bố cục và quy ước đặt tên theo `docs/CONVENTIONS.md` (chuẩn rút từ `demo-service`).

```
CLAUDE.md                        ★ Luật xử lý nghiệp vụ (đọc trước tiên)
pom.xml                          ★ ở gốc, src/ ngang hàng - bố cục Maven chuẩn
mvnw  mvnw.cmd  .mvn/            Maven wrapper
Dockerfile                       build 2 giai đoạn, Java 21
Jenkinsfile                      pipeline CI
docker-compose.yml               service + PostgreSQL 16
migrate.sh                       ./migrate.sh chamcong dev
.env.example                     mẫu biến môi trường (.env KHÔNG commit)

docs/
  CONVENTIONS.md                 ★ chuẩn bố cục & đặt tên
  MIGRATION-PLAN.md              ánh xạ cấu trúc cũ → mới
  01-backend-architecture.md     kiến trúc, REST API, batch job, bảo mật
  02-workflows.md                sơ đồ luồng (Mermaid) - KHÔNG đổi
  workflows.html                 bản render mở bằng trình duyệt

services/chamcong/
  migrations/V1..V5__*.sql       ★ nguồn thật của migration
  config/{dev,prod}/flyway.conf  cấu hình Flyway theo môi trường

scripts/
  create-database.sql            tạo database rỗng
  check-db.sql                   kiểm tra trạng thái database

src/main/java/vn/cty/chamcong/
  MainServiceApplication.java
  config/                        AppProperties, JpaConfig, OpenApiConfig, SecurityConfig
    security/                    AppUserPrincipal, JwtAuthenticationFilter, SecurityUtils
  app/
    controllers/                 *Controller
    dtos/                        *Dto (payload vào)
      filter/                    *Param (tham số lọc)
    response/                    *Response, BaseResponse, ResponsePage, MessageResponse
  domain/
    entities/                    @Entity + Auditable
    enums/                       toàn bộ enum
    repositories/                *Repository, *Specifications, *View
    services/                    *Service (interface)
      impl/                      *ServiceImpl (@Service)
    calc/                        engine tính thuần Java - KHÔNG import Spring
    exceptions/                  ErrorMessageOm, ExceptionOm, GlobalExceptionHandler
    custom/                      @ValidX + XValidator

src/test/java/vn/cty/chamcong/domain/calc/    test JUnit 5 cho engine
```

## Khởi tạo database

Chọn **một** trong ba cách, tuỳ trạng thái máy bạn. Nếu chưa rõ đang ở trạng thái nào,
mở `scripts/check-db.sql` trong DBeaver chạy trước để biết.

**Cách 1 — đã có PostgreSQL, chưa có database `chamcong`**

Chạy `scripts/create-database.sql` (trên database `postgres`) để tạo database rỗng.
Flyway sẽ tự tạo schema `sys/org/att/pay` và chạy V1 → V5 ngay lần khởi động đầu tiên.
Lần đầu này cần đặt `FLYWAY_BASELINE_VERSION=0`.

**Cách 2 — chưa cài PostgreSQL**

```bash
docker compose up -d          # PostgreSQL 16, cổng 5432, mật khẩu 123456
```

Rồi làm như Cách 1 (database `chamcong` đã được tạo sẵn trong container).

**Cách 3 — đã chạy tay 4 file V1→V4 trong DBeaver từ trước**

Không cần làm gì. `spring.flyway.baseline-version=4` (mặc định) khiến Flyway đánh dấu
V1→V4 là đã áp dụng và chỉ chạy V5 (tạo tài khoản admin).

Kiểm tra sau khi chạy: `scripts/check-db.sql` phải cho `sys/org/att/pay` với tổng 58 bảng.

## Chạy backend

`pom.xml` nằm ở **thư mục gốc** của repo (không phải trong `backend/`), và đã khai báo
`src/` nằm ngang hàng `pom.xml` theo bố cục Maven chuẩn, không override `sourceDirectory`.
Chạy Maven từ thư mục gốc:

```bash
mvn spring-boot:run
```

Hoặc trong IntelliJ: **Reload All Maven Projects** → **Build → Rebuild Project** →
Run `MainServiceApplication`.

Biến môi trường (tuỳ chọn, đều có giá trị mặc định cho máy local; đặt trong file `.env`
ở thư mục gốc, ứng dụng tự nạp qua `spring.config.import`):

| Biến | Mặc định | Ghi chú |
|---|---|---|
| `JWT_SECRET` | có sẵn giá trị dev | **bắt buộc** ở profile `prod`, tối thiểu 32 ký tự |
| `DB_URL` | `jdbc:postgresql://localhost:5432/chamcong` | |
| `DB_USER` / `DB_PASSWORD` | `postgres` / `123456` | |
| `SPRING_PROFILES_ACTIVE` | `dev` | |
| `FLYWAY_BASELINE_VERSION` | `4` | đặt `0` khi database còn trống hoàn toàn |

Sau khi lên: `http://localhost:8080/swagger-ui.html`,
kiểm tra sống: `http://localhost:8080/actuator/health`.

Tài khoản đầu tiên do `V5__seed_admin_user.sql` tạo: **admin / Admin@123** — đổi ngay sau
lần đăng nhập đầu.

## Chạy test

```bash
mvn test
```

Toàn bộ test của engine tính công chạy thuần trong bộ nhớ, không cần database và không cần
Spring context — chủ ý để việc sửa luật nghiệp vụ không bao giờ bị ngại vì test chậm.

## Kiến trúc: vì sao engine tính công tách khỏi Spring

`vn.cty.chamcong.timesheet.domain.calc` không import Spring, không đọc database, không đọc
đồng hồ hệ thống. `DailyCalculationService` chỉ làm ba việc: gom dữ liệu, gọi engine, ghi kết quả.

Ranh giới này cho hai thứ:

- **Tính idempotent** — cùng một `DailyCalcInput` luôn cho cùng một `DailyCalcResult`, nên có
  thể tính lại toàn bộ lịch sử công bất cứ lúc nào mà không sợ lệch số.
- **Kiểm thử luật nghiệp vụ trong mili giây** — 24 ca biên trong `CLAUDE.md` mục 10 chạy
  hết chưa tới một giây.

## Cảnh báo về tham số pháp lý

Các mức lương tối thiểu vùng, tỷ lệ bảo hiểm, giảm trừ gia cảnh, biểu thuế TNCN và
ngày nghỉ lễ trong `V4__seed_master_data.sql` lấy theo văn bản có hiệu lực đầu 2026.
**Ngày nghỉ Tết là suy ra từ lịch âm, chưa phải thông báo chính thức** — nhân sự phải đối chiếu
lại trước khi chạy thật.

Khi luật thay đổi: thêm dòng mới với `effective_from` mới, **không sửa dòng cũ** — nếu sửa thì
không tính lại được lương của kỳ quá khứ theo đúng luật thời điểm đó.
