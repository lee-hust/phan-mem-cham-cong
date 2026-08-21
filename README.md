# Phần mềm chấm công

Hệ thống chấm công – tính công – tính lương cho ~2.000 nhân viên.
Java 21 · Spring Boot 3.5 · PostgreSQL 16 · Flyway · ShedLock · IntelliJ IDEA 2026.2.1

Bố cục và quy ước đặt tên theo `docs/CONVENTIONS.md` (chuẩn rút từ `demo-service`).
Luật nghiệp vụ nằm ở `CLAUDE.md` — **đọc file đó trước khi sửa bất cứ dòng code nào**.

## Trạng thái triển khai

| Phần | Trạng thái |
|---|---|
| Schema database 4 lớp + dữ liệu danh mục (V1→V7, 61 bảng) | ✅ đã chạy thật trên PostgreSQL |
| Engine tính công (`DailyCalculator`) | ✅ 24 ca kiểm thử |
| Thuế TNCN, bảo hiểm, quỹ phép năm, geofence | ✅ đã kiểm chứng số liệu |
| Skeleton Spring Boot, bảo mật JWT, phân quyền theo phạm vi dữ liệu | ✅ |
| Entity JPA cho 4 schema + repository | ✅ |
| API: đăng nhập, nhân viên, tra cứu & tính lại bảng công | ✅ |
| Kỳ công, tổng hợp tháng, chốt kỳ | ✅ |
| Tính lương và phiếu lương (nối DB, đúng 10 bước của `CLAUDE.md` §8.1) | ✅ |
| Batch job theo lịch (8 job, có khoá phân tán + nhật ký) | ✅ |
| Báo cáo chuyên cần & lương: nhân viên / phòng ban / công ty, tháng & năm | ✅ |
| Runner sinh dữ liệu chấm công mô phỏng (chỉ dev) | ✅ |
| Thu thập dữ liệu chấm công thật (thiết bị, mobile, Excel) | ⬜ chưa làm |
| Đơn từ và luồng duyệt (API cho người dùng) | ⬜ mới có entity, chưa có service |
| Xoá mềm (`deleted` + `@Where`) cho 19 entity | ⬜ đã thống nhất, chưa làm — xem `docs/RESTRUCTURE-REPORT.md` §4 |

> **Đã chạy `mvn clean test` sau đợt tái cấu trúc — 21/08/2026, BUILD SUCCESS.**
> 158 file main + 4 file test biên dịch sạch với `release 21`; 39 ca kiểm thử pass, 0 lỗi.
> Chi tiết: `docs/TEST-REPORT.md`.

## Nội dung repo

```
CLAUDE.md                        ★ Luật xử lý nghiệp vụ (đọc trước tiên)
pom.xml                          ★ ở gốc, src/ ngang hàng - bố cục Maven chuẩn
mvnw  mvnw.cmd  .mvn/            Maven wrapper
Dockerfile                       build 2 giai đoạn, Java 21
Jenkinsfile                      pipeline CI
docker-compose.yml               service + PostgreSQL
migrate.sh                       ./migrate.sh chamcong dev
.env.example                     mẫu biến môi trường (.env KHÔNG commit)

docs/
  CONVENTIONS.md                 ★ chuẩn bố cục & đặt tên
  MIGRATION-PLAN.md              ánh xạ cấu trúc cũ → mới
  RESTRUCTURE-REPORT.md          kết quả tái cấu trúc, 4 thay đổi phá vỡ API
  01-backend-architecture.md     kiến trúc, REST API, bảo mật
  02-workflows.md                sơ đồ luồng (Mermaid) - KHÔNG đổi
  03-jobs-and-reports.md         ★ job theo lịch, runner mô phỏng, báo cáo
  workflows.html                 bản render mở bằng trình duyệt

services/chamcong/
  migrations/V1..V7__*.sql       ★ nguồn thật của migration
  config/{dev,prod}/flyway.conf  cấu hình Flyway theo môi trường

scripts/
  create-database.sql            tạo database rỗng
  check-db.sql                   kiểm tra trạng thái database

src/main/java/vn/cty/chamcong/            158 file
  MainServiceApplication.java
  config/                        AppProperties, JpaConfig, OpenApiConfig, SchedulerConfig, SecurityConfig
    security/                    AppUserPrincipal, JwtAuthenticationFilter, SecurityUtils
  app/
    controllers/                 Auth, Employee, Timesheet, Job, Report, Simulation
    dtos/                        *Dto (payload vào)
      filter/                    *Param (tham số lọc)
    response/                    *Response, BaseResponse, ResponsePage, MessageResponse
    schedulers/                  AttendanceScheduler, ReportScheduler, MaintenanceScheduler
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

Chọn **một** trong ba cách. Chưa rõ máy đang ở trạng thái nào thì mở `scripts/check-db.sql`
trong DBeaver chạy trước.

**Cách 1 — đã có PostgreSQL, chưa có database `chamcong`**

Chạy `scripts/create-database.sql` (trên database `postgres`) để tạo database rỗng.
Flyway tự tạo schema `sys/org/att/pay` và chạy V1 → V7 ngay lần khởi động đầu tiên.
Lần đầu này cần đặt `FLYWAY_BASELINE_VERSION=0`.

**Cách 2 — chưa cài PostgreSQL**

```bash
docker compose up -d          # PostgreSQL, cổng 5432, mật khẩu 123456
```

Rồi làm như Cách 1 (database `chamcong` đã tạo sẵn trong container).

**Cách 3 — đã chạy tay V1→V4 trong DBeaver từ trước**

Không cần làm gì. `spring.flyway.baseline-version=4` (mặc định) đánh dấu V1→V4 là đã áp dụng
và chỉ chạy V5 → V7.

Sau khi chạy, `scripts/check-db.sql` phải cho `sys/org/att/pay` với **61 bảng**
(58 bảng gốc + `sys.shedlock`, `att.report_attendance`, `pay.report_payroll` từ V6).

> **Không bao giờ sửa file `V1..V7`.** Flyway lưu checksum nội dung file; sửa một ký tự — kể cả
> comment — làm ứng dụng chết lúc khởi động với `Migration checksum mismatch`. Cần đổi thì thêm
> `V8__*.sql`. `V7__drop_dead_simulation_config.sql` tồn tại đúng vì lý do này.

## Chạy backend

`pom.xml` nằm ở **thư mục gốc** repo, `src/` ngang hàng — bố cục Maven chuẩn, không override
`sourceDirectory`. Chạy từ thư mục gốc:

```bash
mvn spring-boot:run
```

Hoặc trong IntelliJ: **Reload All Maven Projects** → **Build → Rebuild Project** →
Run `MainServiceApplication`.

Biến môi trường (đều có mặc định cho máy local; đặt trong `.env` ở thư mục gốc,
ứng dụng tự nạp qua `spring.config.import`):

| Biến | Mặc định | Ghi chú |
|---|---|---|
| `JWT_SECRET` | chuỗi placeholder dùng được ở dev | **bắt buộc** ở profile `prod`, tối thiểu 32 ký tự |
| `POSTGRESQL_DATABASE_URL` | `jdbc:postgresql://localhost:5432/chamcong` | dự phòng `DB_URL` |
| `POSTGRESQL_USERNAME` / `POSTGRESQL_PASSWORD` | `postgres` / `123456` | dự phòng `DB_USER` / `DB_PASSWORD` |
| `SPRING_PROFILES_ACTIVE` | `dev` | |
| `FLYWAY_BASELINE_VERSION` | `4` | đặt `0` khi database còn trống hoàn toàn |
| `SIMULATION_ENABLED` | `true` ở dev, `false` nơi khác | bật runner sinh dữ liệu giả |
| `PORT` | `8080` | |
| `CORS_ORIGINS` | `http://localhost:3000` | |

Sau khi lên: `http://localhost:8080/swagger-ui.html`,
kiểm tra sống: `http://localhost:8080/actuator/health`.

Tài khoản đầu tiên do `V5__seed_admin_user.sql` tạo: **admin / Admin@123** — đổi ngay sau
lần đăng nhập đầu (`must_change_password = TRUE`).

## Job theo lịch và báo cáo

8 job chạy theo `app.scheduler.*` cron (múi giờ `Asia/Ho_Chi_Minh`), mỗi job có khoá phân tán
ShedLock và ghi nhật ký vào `sys.job_execution`:

| Job | Cron | Việc |
|---|---|---|
| `DailyCalcJob` | `0 30 0 * * *` | tính lại công 7 ngày gần nhất |
| `RealtimeCalcJob` | `0 */15 * * * *` | tính công trong ngày |
| `SimulationDailyJob` | `0 5 0 * * *` | sinh chấm công giả cho hôm qua (chỉ khi bật) |
| `MonthlyClosingJob` | `0 0 2 1 * *` | tính công → tổng hợp → chốt kỳ → tính lương tháng trước |
| `MonthlyReportJob` | `0 30 2 1 * *` | dựng báo cáo tháng trước, 3 cấp |
| `YearlyReportJob` | `0 0 3 1 1 *` | dựng báo cáo năm trước |
| `PartitionMaintenanceJob` | `0 0 2 1 * *` | tạo sẵn partition `att.raw_punch` 3 tháng tới |
| `StaleJobCleanupJob` | `0 15 * * * *` | dọn bản ghi `RUNNING` treo |

Chạy tay trọn chuỗi một tháng, không cần chờ tới mùng 1:

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/v1/auth/login \
        -H 'Content-Type: application/json' \
        -d '{"username":"admin","password":"Admin@123"}' | jq -r .accessToken)

# sinh dữ liệu thử (chỉ dev)
curl -X POST localhost:8080/api/v1/simulation/_run \
     -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
     -d '{"from":"2026-08-01","to":"2026-08-24"}'

# tính công → tổng hợp → chốt kỳ → tính lương → dựng báo cáo
curl -X POST localhost:8080/api/v1/job/_run-month-pipeline \
     -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
     -d '{"year":2026,"month":8}'

# đọc kết quả
curl -s localhost:8080/api/v1/report/attendance/company/2026-08 -H "Authorization: Bearer $TOKEN"
curl -s localhost:8080/api/v1/report/payroll/company/2026-08   -H "Authorization: Bearer $TOKEN"
curl -s localhost:8080/api/v1/job                              -H "Authorization: Bearer $TOKEN"
```

Chi tiết: `docs/03-jobs-and-reports.md` và `CLAUDE.md` §13.

> Runner mô phỏng ghi punch, roster và đơn nghỉ **giả** thẳng vào bảng thật. Nó chỉ để dựng dữ
> liệu thử khi chưa có máy chấm công. Đặt `SIMULATION_ENABLED=false` ở mọi môi trường không phải
> máy local.

## Chạy test

```bash
mvn test
```

Test của engine tính công chạy thuần trong bộ nhớ, không cần database và không cần Spring
context — chủ ý để việc sửa luật nghiệp vụ không bao giờ bị ngại vì test chậm.

## Kiến trúc: vì sao engine tính công tách khỏi Spring

`vn.cty.chamcong.domain.calc` không import Spring, không đọc database, không đọc đồng hồ hệ thống.
`DailyCalculationService` chỉ làm ba việc: gom dữ liệu, gọi engine, ghi kết quả.

Ranh giới này cho hai thứ:

- **Tính idempotent** — cùng một `DailyCalcInput` luôn cho cùng một `DailyCalcResult`, nên tính lại
  toàn bộ lịch sử công bất cứ lúc nào cũng không sợ lệch số. Toàn bộ hệ thống job dựng trên tính
  chất này: mọi job đều chạy lại được mà kết quả không đổi.
- **Kiểm thử luật nghiệp vụ trong mili giây** — 24 ca biên trong `CLAUDE.md` mục 10 chạy
  hết chưa tới một giây.

## Cảnh báo về tham số pháp lý

Các mức lương tối thiểu vùng, tỷ lệ bảo hiểm, giảm trừ gia cảnh, biểu thuế TNCN và
ngày nghỉ lễ trong `V4__seed_master_data.sql` lấy theo văn bản có hiệu lực đầu 2026.
**Ngày nghỉ Tết là suy ra từ lịch âm, chưa phải thông báo chính thức** — nhân sự phải đối chiếu
lại trước khi chạy thật.

Khi luật thay đổi: thêm dòng mới với `effective_from` mới, **không sửa dòng cũ** — sửa rồi thì
không tính lại được lương của kỳ quá khứ theo đúng luật thời điểm đó.
