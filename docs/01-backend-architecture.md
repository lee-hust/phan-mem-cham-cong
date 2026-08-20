# Thiết kế Backend — Phần mềm chấm công

Spring Boot 3.5 (Java 21) · PostgreSQL 16 · IntelliJ IDEA 2026.2.1 · ~2.000 nhân viên

---

## 1. Nguyên tắc kiến trúc

**Layer-first phẳng**, theo chuẩn `demo-service`. Package cấp 1 là *tầng*, không phải *nghiệp vụ*.
Không còn `hr/`, `attendance/`, `payroll/`… ở bất kỳ cấp nào của package Java.

```
┌──────────────────────────────────────────────────────────────┐
│  app        controller, dto vào, response ra                  │
├──────────────────────────────────────────────────────────────┤
│  domain     entity, enum, repository, service(+impl), calc,   │
│             exception, custom validator                       │
├──────────────────────────────────────────────────────────────┤
│  config     wiring Spring, bảo mật - không chứa nghiệp vụ     │
└──────────────────────────────────────────────────────────────┘
```

Quy tắc phụ thuộc: `app ↔ domain`, `config → cả hai`.
Service nhận `*Dto`/`*Param` và trả `*Response` (giống demo-service), nên `domain` được phép
import ngược lên `app`; đổi lại `app/dtos` và `app/response` phải là POJO thuần, không logic.

Ràng buộc cứng duy nhất: **`domain/calc` không được import Spring, JPA hay Lombok logging**.
Nhờ vậy toàn bộ engine tính công, thuế, bảo hiểm, quỹ phép unit-test được không cần Spring context.

Chi tiết đầy đủ: `docs/CONVENTIONS.md`.

---

## 2. Cấu trúc package

```
vn.cty.chamcong
├── MainServiceApplication.java
├── config/                       AppProperties, JpaConfig, OpenApiConfig, SecurityConfig
│   └── security/                 AppUserPrincipal, JwtAuthenticationFilter, SecurityUtils
├── app/
│   ├── controllers/              AuthController, EmployeeController, TimesheetController
│   ├── dtos/                     EmployeeDto, LoginDto, RefreshTokenDto, RecalculateDto
│   │   └── filter/               EmployeeParam, TimesheetParam
│   └── response/                 BaseResponse, ResponsePage, MessageResponse,
│                                 EmployeeResponse, TokenResponse, CurrentUserResponse,
│                                 AttendanceDailyResponse
└── domain/
    ├── entities/                 22 entity + Auditable (@MappedSuperclass)
    ├── enums/                    15 enum
    ├── repositories/             19 repository / specification / projection
    ├── services/                 AuthService, EmployeeService, JwtService,
    │   │                         CalcConfigService, DailyCalculationService,
    │   │                         TimesheetRecalculationService
    │   └── impl/                 6 lớp *ServiceImpl tương ứng
    ├── calc/                     25 lớp engine tính thuần Java
    ├── exceptions/               BaseErrorMessage, ErrorMessageOm, ExceptionOm,
    │                             AttendanceLockedException, GlobalExceptionHandler
    └── custom/                   @ValidX + XValidator
```

Quy ước đặt tên (rút gọn — bản đầy đủ ở `docs/CONVENTIONS.md`):

| Loại | Package | Mẫu tên |
|---|---|---|
| Entity | `domain/entities` | `<Danh từ>` không hậu tố |
| Enum | `domain/enums` | `<Danh từ>` |
| Repository | `domain/repositories` | `<Entity>Repository` |
| Service | `domain/services` (+`impl`) | `<Chủ đề>Service` / `<Chủ đề>ServiceImpl` |
| Controller | `app/controllers` | `<Tài nguyên>Controller` |
| Payload vào | `app/dtos` | `<Chủ đề>Dto` |
| Tham số lọc | `app/dtos/filter` | `<Chủ đề>Param` |
| Payload ra | `app/response` | `<Chủ đề>Response` |
| Engine tính | `domain/calc` | `<Chủ đề>Calculator` |

---

## 3. Stack & thư viện

| Thành phần | Lựa chọn | Lý do |
|---|---|---|
| Java | 21 (LTS) | virtual thread cho ingest đồng thời |
| Spring Boot | 3.5.x | |
| ORM | Spring Data JPA + Hibernate 6 | |
| Truy vấn động | JPA Specification (+ jOOQ nếu cần báo cáo phức tạp) | |
| Migration | **Flyway** | phiên bản hoá schema, chạy được từ DBeaver lẫn app |
| Bảo mật | Spring Security + JWT (access 30', refresh 14d) | |
| Batch | Spring Batch + `@Scheduled` + ShedLock | tránh chạy trùng khi scale nhiều instance |
| Cache | Caffeine (L1) — Redis (L2, tuỳ chọn) | cache shift/holiday/config |
| Ghi log ingest | `INSERT ... ON CONFLICT DO NOTHING` batch 500 dòng | idempotent |
| Tài liệu API | springdoc-openapi 2.x → Swagger UI | |
| Excel | Apache POI (SXSSF streaming) | import/export vài chục nghìn dòng |
| PDF | OpenPDF / Flying Saucer | phiếu lương |
| Test | JUnit 5, AssertJ, **Testcontainers PostgreSQL** | test engine tính công trên DB thật |
| Mapper | MapStruct | |
| Connection pool | HikariCP, `maximum-pool-size = 20` | |

---

## 4. Bảo mật & phân quyền

**Xác thực**: JWT. Access token chứa `sub` (userId), `eid` (employeeId), `roles`, `scope`, `did` (departmentId), `bid` (branchId).
Refresh token lưu **hash** trong `sys.refresh_token`, rotate mỗi lần refresh, thu hồi được.

**Phân quyền 2 tầng**

1. *Chức năng* — `@PreAuthorize("hasAuthority('timesheet:lock')")` trên method service.
2. *Dữ liệu* — `data_scope` của role, áp bằng `DataScopeSpecifications` nối thêm điều kiện vào Specification:

| data_scope | Điều kiện thêm vào query |
|---|---|
| `ALL` | không thêm |
| `BRANCH` | `employee.branch_id = :currentBranchId` |
| `DEPARTMENT` | `employee.department_id = :currentDeptId` |
| `DEPARTMENT_TREE` | `department.tree_path LIKE :currentDeptPath \|\| '%'` |
| `SELF` | `employee.id = :currentEmployeeId` |

**Quy tắc bất di bất dịch**: mọi truy vấn danh sách nhân viên đều nối thêm
`DataScopeSpecifications.forPrincipal(...)`, và mọi endpoint lấy chi tiết theo id đều gọi
kiểm tra phạm vi trước khi trả dữ liệu. Bộ lọc danh sách không tự bảo vệ được đường dẫn
`GET /{id}` — quên bước thứ hai là người dùng đoán id để đọc hồ sơ phòng ban khác.
Không được viết native query bỏ qua tầng này.

Ngoài ra: BCrypt (strength 12), khoá tài khoản sau 5 lần sai, rate-limit `POST /auth/login`
và endpoint chấm công mobile (Bucket4j, 10 req/phút/thiết bị), CORS whitelist, audit mọi thao tác
duyệt / chốt kỳ / sửa công.

---

## 5. REST API (rút gọn)

Base path `/api/v1`. Trả `application/json`, lỗi theo RFC 7807 Problem Detail.

### Xác thực
| Method | Path | Mô tả |
|---|---|---|
| POST | `/auth/login` | đăng nhập, trả access + refresh |
| POST | `/auth/refresh` | làm mới token |
| POST | `/auth/logout` | thu hồi refresh token |
| GET | `/auth/me` | thông tin user + quyền hiện tại |

### Nhân sự
| Method | Path | Mô tả |
|---|---|---|
| GET | `/employees` | tìm kiếm, phân trang, lọc theo phòng ban/chi nhánh/trạng thái |
| POST | `/employees` | tạo mới |
| GET/PUT | `/employees/{id}` | chi tiết / cập nhật |
| POST | `/employees/import` | import Excel |
| GET/POST | `/employees/{id}/contracts` | hợp đồng |
| GET | `/departments/tree` | cây phòng ban |

### Chấm công
| Method | Path | Mô tả |
|---|---|---|
| POST | `/attendance/checkin` | chấm công mobile/web (body: lat, lng, accuracy, photo, deviceUuid) |
| POST | `/attendance/punches/batch` | thiết bị/middleware đẩy log hàng loạt (idempotent) |
| GET | `/attendance/punches` | tra cứu log thô |
| GET | `/attendance/my-today` | trạng thái chấm công hôm nay của tôi |
| POST | `/attendance/import` | upload Excel → trả `batchId` |
| GET | `/attendance/import/{batchId}` | tiến độ + file lỗi |
| GET/POST | `/devices` | quản lý máy chấm công |
| POST | `/devices/{id}/sync` | kéo log thủ công |
| POST | `/devices/{id}/push-users` | đẩy danh sách nhân viên xuống máy |

### Ca & phân ca
| Method | Path | Mô tả |
|---|---|---|
| GET/POST/PUT | `/shifts` | ca làm việc |
| GET/POST | `/work-schedules` | mẫu lịch |
| POST | `/rosters/generate` | sinh lịch từ mẫu cho khoảng ngày |
| GET | `/rosters` | xem lịch (theo phòng ban / tháng) |
| PUT | `/rosters/{employeeId}/{date}` | đổi ca 1 ngày |
| GET/POST | `/holidays` | ngày lễ |

### Đơn từ
| Method | Path | Mô tả |
|---|---|---|
| POST | `/leave-requests` | tạo đơn nghỉ (DRAFT) |
| POST | `/leave-requests/{id}/submit` | gửi duyệt |
| POST | `/leave-requests/{id}/cancel` | huỷ / thu hồi |
| GET | `/leave-balances/me?year=2026` | quỹ phép của tôi |
| POST | `/overtime-requests` … | tương tự |
| POST | `/adjustment-requests` … | tương tự |
| GET | `/approvals/inbox` | hộp thư duyệt của tôi |
| POST | `/approvals/{taskId}/approve` \| `/reject` \| `/delegate` | quyết định |

### Bảng công
| Method | Path | Mô tả |
|---|---|---|
| GET | `/timesheet/daily?employeeId&from&to` | công theo ngày |
| GET | `/timesheet/daily/{id}/trace` | giải thích chi tiết cách tính 1 ngày |
| POST | `/timesheet/recalculate` | tính lại (employeeIds, from, to) |
| GET | `/timesheet/periods` | danh sách kỳ công |
| POST | `/timesheet/periods/{id}/calculate` | tính tổng hợp cả kỳ (async → jobId) |
| POST | `/timesheet/periods/{id}/lock` \| `/unlock` | chốt / mở kỳ |
| GET | `/timesheet/summary?periodId` | bảng công tháng |
| GET | `/timesheet/export?periodId&format=xlsx` | xuất Excel |

### Lương
| Method | Path | Mô tả |
|---|---|---|
| POST | `/payroll/periods` | tạo kỳ lương từ kỳ công đã LOCKED |
| POST | `/payroll/periods/{id}/calculate` | tính lương (async) |
| GET | `/payroll/payslips?periodId` | bảng lương |
| GET | `/payroll/payslips/{id}` | chi tiết phiếu lương |
| POST | `/payroll/periods/{id}/publish` | phát hành phiếu lương cho nhân viên |
| GET | `/payroll/payslips/me?period=2026-08` | phiếu lương của tôi |

**Quy ước chung**
- Phân trang: `?page=0&size=20&sort=field,asc` → trả `{content, page, size, totalElements, totalPages}`.
- Thời gian: ISO-8601 kèm offset (`2026-08-19T08:03:12+07:00`). Server lưu `TIMESTAMPTZ`.
- Idempotency: các endpoint ghi nhận punch nhận header `Idempotency-Key`.
- Lỗi nghiệp vụ: HTTP 409 + `errorCode` dạng `LEAVE_BALANCE_EXCEEDED`.

---

## 6. Xử lý tải & đồng thời (2.000 nhân viên)

**Điểm nóng**: 07:45–08:15 và 17:00–17:30 — có thể ~1.500 punch trong 10 phút (≈3 req/s trung bình,
đỉnh ~30 req/s). Không lớn, nhưng thiết kế phải chịu được burst và retry của thiết bị.

| Vấn đề | Giải pháp |
|---|---|
| Ghi trùng khi thiết bị đồng bộ lại | `dedupe_hash` + `UNIQUE(punch_time, dedupe_hash)` + `ON CONFLICT DO NOTHING` |
| Ghi thô chậm làm nghẽn API | Ingest chỉ **INSERT** vào `att.raw_punch`, trả 202 ngay; tính công chạy async |
| Bảng log phình to | Partition theo tháng; job tạo partition trước 3 tháng; detach + archive sau 24 tháng |
| Tính công toàn công ty | Spring Batch partitioned step, chia theo `employee_id % N`, chunk 200, chạy 4–8 thread |
| Nhiều instance chạy trùng job | ShedLock trên bảng khoá trong Postgres |
| Tranh chấp cập nhật quỹ phép | `@Version` (optimistic lock) trên `leave_balance` + retry 3 lần |
| Duyệt đơn đồng thời 2 tab | `@Version` trên request + `approval_task` UNIQUE(request_type, request_id, step_order) |
| Truy vấn báo cáo nặng | Đọc từ `timesheet_summary` đã tính sẵn, không tính lại on-the-fly |

**Tính công là idempotent**: `DailyCalculationService.calculate(employeeId, date)` luôn xoá kết quả cũ
(nếu chưa `is_locked`) và tính lại từ `raw_punch + roster + holiday + đơn từ đã duyệt`.
Chạy 100 lần cho ra kết quả giống nhau — đây là bất biến quan trọng nhất của hệ thống.

---

## 7. Batch job

| Job | Lịch | Nội dung |
|---|---|---|
| `DeviceSyncJob` | mỗi 5 phút | kéo log từ máy chấm công TCP, ghi `raw_punch`, cập nhật heartbeat |
| `DailyCalcJob` | 00:30 hằng ngày | tính công N ngày gần nhất (`attendance.recalc_days_back`), bỏ qua ngày đã khoá |
| `RealtimeCalcJob` | mỗi 15 phút | tính công **ngày hôm nay** để nhân viên xem được ngay |
| `RosterGenerateJob` | 01:00 ngày 25 | sinh `att.roster` cho tháng sau từ `employee_schedule` |
| `LeaveAccrualJob` | 00:10 ngày 01/01 | khởi tạo `leave_balance` năm mới, cộng phép thâm niên, chuyển phép tồn |
| `LeaveExpireJob` | 00:10 ngày 01/04 | xoá phép chuyển sang chưa dùng (theo `leave.carry_over_expire_month`) |
| `ApprovalSlaJob` | mỗi giờ | nhắc/leo thang đơn quá hạn duyệt |
| `OutboxRelayJob` | mỗi 10 giây | phát sự kiện chưa publish → notification |
| `PartitionMaintenanceJob` | 02:00 ngày 01 | tạo partition 3 tháng tới, archive partition > 24 tháng |
| `ContractExpiryJob` | 08:00 hằng ngày | cảnh báo hợp đồng sắp hết hạn (30/15/7 ngày) |

Mọi job ghi lại `sys.job_execution` (số bản ghi xử lý, lỗi, thời gian) — bắt buộc.

---

## 8. Cấu hình kết nối (application.yml)

```yaml
spring:
  application.name: chamcong
  datasource:
    url: jdbc:postgresql://localhost:5432/chamcong?currentSchema=public&reWriteBatchedInserts=true
    username: ${DB_USER:postgres}
    password: ${DB_PASSWORD}
    hikari:
      maximum-pool-size: 20
      minimum-idle: 5
      connection-timeout: 30000
  jpa:
    hibernate.ddl-auto: validate      # KHÔNG BAO GIỜ dùng update/create
    open-in-view: false
    properties:
      hibernate:
        jdbc.batch_size: 100
        order_inserts: true
        order_updates: true
        default_schema: public
  flyway:
    enabled: true
    locations: classpath:db/migration
    schemas: sys,org,att,pay
    baseline-on-migrate: true
  jackson:
    time-zone: Asia/Ho_Chi_Minh
    default-property-inclusion: non_null

server:
  port: 8080
  forward-headers-strategy: framework

app:
  timezone: Asia/Ho_Chi_Minh
  jwt:
    secret: ${JWT_SECRET}
    access-token-minutes: 30
    refresh-token-days: 14
  storage:
    type: LOCAL              # LOCAL | S3 | MINIO
    base-path: /var/chamcong/files
```

Đặt `spring.jpa.hibernate.ddl-auto: validate` — schema chỉ thay đổi qua Flyway.
Migration nằm ở `services/chamcong/migrations/`; Maven đóng gói vào classpath `db/migration`
(xem `<resources>` trong `pom.xml`). Chạy tay: `./migrate.sh chamcong dev`.

---

## 9. Thứ tự triển khai đề xuất

| Giai đoạn | Nội dung | Ước lượng |
|---|---|---|
| 1 | Schema + Flyway + auth/phân quyền + CRUD nhân sự | 2 tuần |
| 2 | Thiết bị + ingest log + import Excel + chấm công mobile | 2 tuần |
| 3 | Ca, lịch, phân ca, ngày lễ | 1,5 tuần |
| 4 | Engine tính công ngày + màn hình công cá nhân | 2,5 tuần |
| 5 | Đơn từ + luồng duyệt cấu hình được | 2 tuần |
| 6 | Kỳ công, chốt kỳ, xuất Excel, báo cáo | 1,5 tuần |
| 7 | Tính lương, bảo hiểm, thuế TNCN, phiếu lương | 3 tuần |
| 8 | Tối ưu, load test, bàn giao | 1,5 tuần |

Giai đoạn 4 là rủi ro cao nhất — viết test trước (TDD) cho `DailyCalculator` với đầy đủ
tình huống biên trong `CLAUDE.md` mục "Bộ ca kiểm thử bắt buộc".
