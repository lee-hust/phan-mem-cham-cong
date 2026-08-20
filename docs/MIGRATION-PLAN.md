# MIGRATION-PLAN.md — Kế hoạch tái cấu trúc `phan-mem-cham-cong`

> Đưa `D:\phan-mem-cham-cong` về đúng chuẩn trong `docs/CONVENTIONS.md`
> (rút từ `D:\demo-service`).
>
> **Cam kết:** không sửa một luật nghiệp vụ nào. Mọi công thức tính công, tính lương,
> quy tắc quỹ phép, luật duyệt đơn, luật chốt kỳ trong `CLAUDE.md` và mọi luồng trong
> `docs/02-workflows.md` giữ nguyên. Đây là thao tác **dời chỗ + đổi tên + tách lớp**,
> không phải viết lại.

**Quy mô:** 111 file Java `src/main` + 4 file test → 121 file sau khi tách interface/impl
và thêm 9 lớp hạ tầng mới. Không có va chạm tên class nào trong layout phẳng (đã kiểm tra).

---

## 1. Ảnh 2 chiều: trước và sau

<table>
<tr><th>Hiện tại</th><th>Sau khi chuẩn hoá</th></tr>
<tr><td valign="top">

```
phan-mem-cham-cong/
├── .idea/            ✗ commit nhầm
├── chamcong.iml      ✗ commit nhầm
├── target/           ✗ commit nhầm
├── .env              ✗ commit nhầm
├── db/               ✗ trùng
├── pom.xml
├── docker-compose.yml
├── CLAUDE.md
├── README.md
├── docs/
│   ├── 01-kien-truc-backend.md
│   ├── 02-workflows.md
│   └── workflows.html
├── scripts/
│   ├── kiem-tra-db.sql
│   └── tao-database.sql
├── postman/
└── backend/
    └── src/
        ├── main/java/vn/cty/chamcong/
        │   ├── ChamCongApplication.java
        │   ├── attendance/{domain,infrastructure}
        │   ├── common/{config,dto,entity,
        │   │            exception,security}
        │   ├── hr/{api,application,domain,
        │   │        infrastructure}
        │   ├── payroll/domain/calc
        │   ├── request/{domain,infrastructure}
        │   ├── schedule/{domain,infrastructure}
        │   ├── sys/{api,application,domain,
        │   │         infrastructure}
        │   └── timesheet/{api,application,
        │                  domain,infrastructure}
        └── main/resources/db/migration/   ✗ trùng
```

</td><td valign="top">

```
phan-mem-cham-cong/
├── .mvn/wrapper/     ✚
├── mvnw  mvnw.cmd    ✚
├── pom.xml
├── Dockerfile        ✚
├── Jenkinsfile       ✚
├── docker-compose.yml
├── migrate.sh        ✚
├── .env.example      ✚
├── .gitignore        (mở rộng)
├── CLAUDE.md
├── README.md
├── docs/
│   ├── CONVENTIONS.md         ✚
│   ├── MIGRATION-PLAN.md      ✚
│   ├── 01-backend-architecture.md
│   ├── 02-workflows.md
│   └── workflows.html
├── scripts/
│   ├── create-database.sql
│   └── check-db.sql
├── services/chamcong/         ✚
│   ├── config/{dev,prod}/flyway.conf
│   └── migrations/V1…V5__*.sql
├── postman/
└── src/
    ├── main/java/vn/cty/chamcong/
    │   ├── MainServiceApplication.java
    │   ├── config/
    │   │   └── security/
    │   ├── app/
    │   │   ├── controllers/
    │   │   ├── dtos/
    │   │   │   └── filter/
    │   │   └── response/
    │   └── domain/
    │       ├── entities/
    │       ├── enums/
    │       ├── repositories/
    │       ├── services/
    │       │   └── impl/
    │       ├── calc/
    │       ├── exceptions/
    │       └── custom/
    ├── main/resources/application.yml
    └── test/java/vn/cty/chamcong/domain/calc/
```

</td></tr>
</table>

---

## 2. Bảng ánh xạ đầy đủ 111 file

Ký hiệu: **M** dời chỗ (đổi `package` + `import`, thân class không đổi) · **R** đổi tên ·
**S** tách interface + impl · **T** đổi kiểu (`record` → `class` Lombok) · **X** xoá · **✚** tạo mới

### 2.1 Điểm vào & cấu hình (5 file)

| # | Cũ | Mới | |
|--:|---|---|:-:|
| 1 | `ChamCongApplication.java` | `MainServiceApplication.java` | R |
| 2 | `common/config/AppProperties.java` | `config/AppProperties.java` | M |
| 3 | `common/config/JpaConfig.java` | `config/JpaConfig.java` | M |
| 4 | `common/config/OpenApiConfig.java` | `config/OpenApiConfig.java` | M |
| 5 | `common/config/SecurityConfig.java` | `config/SecurityConfig.java` | M |

> **Quyết định mở:** `demo-service` đặt tên lớp khởi động là `MainServiceApplication`.
> Đổi tên là thao tác thuần cơ học, rủi ro bằng 0. Nếu anh thấy `ChamCongApplication`
> dễ đọc hơn thì giữ lại — đây là chỗ duy nhất trong kế hoạch tôi để anh chọn.

### 2.2 Bảo mật (5 file)

| # | Cũ | Mới | |
|--:|---|---|:-:|
| 6 | `common/security/AppUserPrincipal.java` | `config/security/AppUserPrincipal.java` | M |
| 7 | `common/security/JwtAuthenticationFilter.java` | `config/security/JwtAuthenticationFilter.java` | M |
| 8 | `common/security/SecurityUtils.java` | `config/security/SecurityUtils.java` | M |
| 9 | `common/security/JwtService.java` | `domain/services/JwtService.java` **+** `domain/services/impl/JwtServiceImpl.java` | S |
| 10 | `common/security/DataScope.java` | `domain/enums/DataScope.java` | M |

### 2.3 Xử lý lỗi (4 file cũ → 5 file mới)

| # | Cũ | Mới | |
|--:|---|---|:-:|
| 11 | `common/exception/BusinessException.java` | *bỏ* — thay bằng `ExceptionOm` | X |
| 12 | `common/exception/ErrorCode.java` | gộp vào `domain/exceptions/ErrorMessageOm.java` | R |
| 13 | `common/exception/GlobalExceptionHandler.java` | `domain/exceptions/GlobalExceptionHandler.java` | M |
| 14 | `timesheet/domain/calc/AttendanceLockedException.java` | `domain/exceptions/AttendanceLockedException.java` | M |
| — | — | `domain/exceptions/BaseErrorMessage.java` | ✚ |
| — | — | `domain/exceptions/ExceptionOm.java` | ✚ |

### 2.4 Response dùng chung (1 file cũ → 3 file mới)

| # | Cũ | Mới | |
|--:|---|---|:-:|
| 15 | `common/dto/PageResponse.java` | *bỏ* — thay bằng `ResponsePage<T,S>` | X |
| — | — | `app/response/ResponsePage.java` (copy từ demo-service) | ✚ |
| — | — | `app/response/BaseResponse.java` (copy từ demo-service) | ✚ |
| — | — | `app/response/MessageResponse.java` (copy từ demo-service) | ✚ |

### 2.5 Entity — 22 file → `domain/entities/`

| # | Cũ | Mới | |
|--:|---|---|:-:|
| 16 | `common/entity/Auditable.java` | `domain/entities/Auditable.java` (thêm trường `deleted`) | M |
| 17 | `attendance/domain/RawPunch.java` | `domain/entities/RawPunch.java` | M |
| 18 | `hr/domain/Branch.java` | `domain/entities/Branch.java` | M |
| 19 | `hr/domain/Department.java` | `domain/entities/Department.java` | M |
| 20 | `hr/domain/Employee.java` | `domain/entities/Employee.java` | M |
| 21 | `hr/domain/EmployeeContract.java` | `domain/entities/EmployeeContract.java` | M |
| 22 | `hr/domain/JobPosition.java` | `domain/entities/JobPosition.java` | M |
| 23 | `request/domain/AdjustmentRequest.java` | `domain/entities/AdjustmentRequest.java` | M |
| 24 | `request/domain/LeaveRequest.java` | `domain/entities/LeaveRequest.java` | M |
| 25 | `request/domain/LeaveRequestDay.java` | `domain/entities/LeaveRequestDay.java` | M |
| 26 | `request/domain/LeaveType.java` | `domain/entities/LeaveType.java` | M |
| 27 | `request/domain/OvertimeRequest.java` | `domain/entities/OvertimeRequest.java` | M |
| 28 | `schedule/domain/Holiday.java` | `domain/entities/Holiday.java` | M |
| 29 | `schedule/domain/Roster.java` | `domain/entities/Roster.java` | M |
| 30 | `schedule/domain/Shift.java` | `domain/entities/Shift.java` | M |
| 31 | `schedule/domain/ShiftBreak.java` | `domain/entities/ShiftBreak.java` | M |
| 32 | `sys/domain/AppUser.java` | `domain/entities/AppUser.java` | M |
| 33 | `sys/domain/Permission.java` | `domain/entities/Permission.java` | M |
| 34 | `sys/domain/RefreshToken.java` | `domain/entities/RefreshToken.java` | M |
| 35 | `sys/domain/Role.java` | `domain/entities/Role.java` | M |
| 36 | `sys/domain/SysConfig.java` | `domain/entities/SysConfig.java` | M |
| 37 | `timesheet/domain/AttendanceDaily.java` | `domain/entities/AttendanceDaily.java` | M |

### 2.6 Enum — 15 file → `domain/enums/`

| # | Cũ | Mới | |
|--:|---|---|:-:|
| 38 | `attendance/domain/InvalidReason.java` | `domain/enums/InvalidReason.java` | M |
| 39 | `attendance/domain/PunchSource.java` | `domain/enums/PunchSource.java` | M |
| 40 | `hr/domain/ContractType.java` | `domain/enums/ContractType.java` | M |
| 41 | `hr/domain/EmployeeType.java` | `domain/enums/EmployeeType.java` | M |
| 42 | `hr/domain/EmploymentStatus.java` | `domain/enums/EmploymentStatus.java` | M |
| 43 | `request/domain/RequestStatus.java` | `domain/enums/RequestStatus.java` | M |
| 44 | `payroll/domain/calc/CeilingBase.java` | `domain/enums/CeilingBase.java` | M |
| 45 | `timesheet/domain/calc/AttendanceStatus.java` | `domain/enums/AttendanceStatus.java` | M |
| 46 | `timesheet/domain/calc/DayType.java` | `domain/enums/DayType.java` | M |
| 47 | `timesheet/domain/calc/LeaveSession.java` | `domain/enums/LeaveSession.java` | M |
| 48 | `timesheet/domain/calc/MinuteRounding.java` | `domain/enums/MinuteRounding.java` | M |
| 49 | `timesheet/domain/calc/MissingPunchPolicy.java` | `domain/enums/MissingPunchPolicy.java` | M |
| 50 | `timesheet/domain/calc/PairStrategy.java` | `domain/enums/PairStrategy.java` | M |
| 51 | `timesheet/domain/calc/PunchRole.java` | `domain/enums/PunchRole.java` | M |
| — | `common/security/DataScope.java` | *(đã liệt kê ở #10)* | M |

> ⚠ 8 enum từ `#44`–`#51` đang nằm trong `domain/calc` và **được engine thuần Java sử dụng**.
> Sau khi dời sang `domain/enums`, `domain/calc` sẽ import ngược lên `domain/enums`.
> Điều này **không phá** luật "calc không import Spring" vì enum là Java thuần.
> Xác nhận bằng cách chạy 4 test class mà không cần Spring context.

### 2.7 Repository & truy vấn — 19 file → `domain/repositories/`

| # | Cũ | Mới | |
|--:|---|---|:-:|
| 52 | `attendance/infrastructure/RawPunchRepository.java` | `domain/repositories/RawPunchRepository.java` | M |
| 53 | `hr/infrastructure/BranchRepository.java` | `domain/repositories/BranchRepository.java` | M |
| 54 | `hr/infrastructure/DepartmentRepository.java` | `domain/repositories/DepartmentRepository.java` | M |
| 55 | `hr/infrastructure/EmployeeContractRepository.java` | `domain/repositories/EmployeeContractRepository.java` | M |
| 56 | `hr/infrastructure/EmployeeRepository.java` | `domain/repositories/EmployeeRepository.java` | M |
| 57 | `hr/application/DataScopeSpecifications.java` | `domain/repositories/DataScopeSpecifications.java` | M |
| 58 | `request/infrastructure/AdjustmentRequestRepository.java` | `domain/repositories/AdjustmentRequestRepository.java` | M |
| 59 | `request/infrastructure/LeaveRequestDayRepository.java` | `domain/repositories/LeaveRequestDayRepository.java` | M |
| 60 | `request/infrastructure/LeaveRequestRepository.java` | `domain/repositories/LeaveRequestRepository.java` | M |
| 61 | `request/infrastructure/LeaveTypeRepository.java` | `domain/repositories/LeaveTypeRepository.java` | M |
| 62 | `request/infrastructure/OvertimeRequestRepository.java` | `domain/repositories/OvertimeRequestRepository.java` | M |
| 63 | `request/infrastructure/ApprovedLeaveDayView.java` | `domain/repositories/ApprovedLeaveDayView.java` | M |
| 64 | `schedule/infrastructure/HolidayRepository.java` | `domain/repositories/HolidayRepository.java` | M |
| 65 | `schedule/infrastructure/RosterRepository.java` | `domain/repositories/RosterRepository.java` | M |
| 66 | `schedule/infrastructure/ShiftRepository.java` | `domain/repositories/ShiftRepository.java` | M |
| 67 | `sys/infrastructure/AppUserRepository.java` | `domain/repositories/AppUserRepository.java` | M |
| 68 | `sys/infrastructure/RefreshTokenRepository.java` | `domain/repositories/RefreshTokenRepository.java` | M |
| 69 | `sys/infrastructure/SysConfigRepository.java` | `domain/repositories/SysConfigRepository.java` | M |
| 70 | `timesheet/infrastructure/AttendanceDailyRepository.java` | `domain/repositories/AttendanceDailyRepository.java` | M |

### 2.8 Engine tính thuần — 25 file → `domain/calc/`

| # | Cũ | Mới | |
|--:|---|---|:-:|
| 71 | `attendance/domain/GeoPoint.java` | `domain/calc/GeoPoint.java` | M |
| 72 | `attendance/domain/GeofenceValidator.java` | `domain/calc/GeofenceValidator.java` | M |
| 73 | `payroll/domain/calc/InsuranceCalculator.java` | `domain/calc/InsuranceCalculator.java` | M |
| 74 | `payroll/domain/calc/InsuranceLine.java` | `domain/calc/InsuranceLine.java` | M |
| 75 | `payroll/domain/calc/InsurancePolicy.java` | `domain/calc/InsurancePolicy.java` | M |
| 76 | `payroll/domain/calc/InsuranceResult.java` | `domain/calc/InsuranceResult.java` | M |
| 77 | `payroll/domain/calc/PitCalculator.java` | `domain/calc/PitCalculator.java` | M |
| 78 | `payroll/domain/calc/TaxBracket.java` | `domain/calc/TaxBracket.java` | M |
| 79 | `payroll/domain/calc/TaxSetting.java` | `domain/calc/TaxSetting.java` | M |
| 80 | `request/domain/calc/LeaveEntitlementCalculator.java` | `domain/calc/LeaveEntitlementCalculator.java` | M |
| 81 | `timesheet/domain/calc/AdjustmentOverride.java` | `domain/calc/AdjustmentOverride.java` | M |
| 82 | `timesheet/domain/calc/BreakSpec.java` | `domain/calc/BreakSpec.java` | M |
| 83 | `timesheet/domain/calc/CalcConfig.java` | `domain/calc/CalcConfig.java` | M |
| 84 | `timesheet/domain/calc/DailyCalcInput.java` | `domain/calc/DailyCalcInput.java` | M |
| 85 | `timesheet/domain/calc/DailyCalcResult.java` | `domain/calc/DailyCalcResult.java` | M |
| 86 | `timesheet/domain/calc/DailyCalculator.java` | `domain/calc/DailyCalculator.java` | M |
| 87 | `timesheet/domain/calc/LeaveSpan.java` | `domain/calc/LeaveSpan.java` | M |
| 88 | `timesheet/domain/calc/NightCalculator.java` | `domain/calc/NightCalculator.java` | M |
| 89 | `timesheet/domain/calc/OvertimeApproval.java` | `domain/calc/OvertimeApproval.java` | M |
| 90 | `timesheet/domain/calc/PunchPairing.java` | `domain/calc/PunchPairing.java` | M |
| 91 | `timesheet/domain/calc/PunchRecord.java` | `domain/calc/PunchRecord.java` | M |
| 92 | `timesheet/domain/calc/PunchUsage.java` | `domain/calc/PunchUsage.java` | M |
| 93 | `timesheet/domain/calc/RosterDay.java` | `domain/calc/RosterDay.java` | M |
| 94 | `timesheet/domain/calc/ShiftSpec.java` | `domain/calc/ShiftSpec.java` | M |
| 95 | `timesheet/domain/calc/TimeRange.java` | `domain/calc/TimeRange.java` | M |

**Toàn bộ 25 file này chỉ đổi dòng `package` và dòng `import`. Thân class bất biến —
đây là nơi chứa mọi công thức tính công, thuế, bảo hiểm, quỹ phép.**

### 2.9 Service — 6 file → 12 file (`domain/services/` + `impl/`)

| # | Cũ | Interface mới | Impl mới | |
|--:|---|---|---|:-:|
| 96 | `hr/application/EmployeeService.java` | `domain/services/EmployeeService.java` | `domain/services/impl/EmployeeServiceImpl.java` | S |
| 97 | `sys/application/AuthService.java` | `domain/services/AuthService.java` | `domain/services/impl/AuthServiceImpl.java` | S |
| 98 | `timesheet/application/CalcConfigProvider.java` | `domain/services/CalcConfigService.java` | `domain/services/impl/CalcConfigServiceImpl.java` | S R |
| 99 | `timesheet/application/DailyCalculationService.java` | `domain/services/DailyCalculationService.java` | `domain/services/impl/DailyCalculationServiceImpl.java` | S |
| 100 | `timesheet/application/TimesheetRecalculationService.java` | `domain/services/TimesheetRecalculationService.java` | `domain/services/impl/TimesheetRecalculationServiceImpl.java` | S |
| — | `common/security/JwtService.java` | *(đã liệt kê ở #9)* | | S |

Cách tách, áp dụng như nhau cho cả 6:

1. Copy file cũ sang `domain/services/impl/<X>ServiceImpl.java`, đổi tên class thành `<X>ServiceImpl`,
   thêm `implements <X>Service`, giữ `@Service`, đổi `@Autowired` field (nếu có) thành
   `private final` + `@RequiredArgsConstructor`, thêm `@Override` cho method public.
2. Tạo `domain/services/<X>Service.java` chỉ chứa chữ ký của các method `public` — **không** chứa
   method `private`, không chứa `@Transactional`.
3. Mọi nơi inject vẫn khai báo kiểu `<X>Service` — không nơi nào tham chiếu tới `<X>ServiceImpl`.

`CalcConfigProvider` → `CalcConfigService` là lần đổi tên duy nhất ở tầng service, để tuân
hậu tố bắt buộc `*Service`.

### 2.10 Controller & payload — 8 file

| # | Cũ | Mới | |
|--:|---|---|:-:|
| 101 | `hr/api/EmployeeController.java` | `app/controllers/EmployeeController.java` | M |
| 102 | `sys/api/AuthController.java` | `app/controllers/AuthController.java` | M |
| 103 | `timesheet/api/TimesheetController.java` | `app/controllers/TimesheetController.java` | M |
| 104 | `hr/api/dto/EmployeeCreateRequest.java` (record) | `app/dtos/EmployeeDto.java` (class `@Data`) | R T |
| 105 | `sys/api/dto/LoginRequest.java` (record) | `app/dtos/LoginDto.java` (class `@Data`) | R T |
| 106 | `sys/api/dto/RefreshRequest.java` (record) | `app/dtos/RefreshTokenDto.java` (class `@Data`) | R T |
| 107 | `timesheet/api/dto/RecalculateRequest.java` (record) | `app/dtos/RecalculateDto.java` (class `@Data`) | R T |
| 108 | `hr/api/dto/EmployeeSummary.java` (record) | `app/response/EmployeeResponse.java` (class `@Data`) | R T |
| 109 | `sys/api/dto/CurrentUserResponse.java` (record) | `app/response/CurrentUserResponse.java` (class `@Data`) | M T |
| 110 | `sys/api/dto/TokenResponse.java` (record) | `app/response/TokenResponse.java` (class `@Data`) | M T |
| 111 | `timesheet/api/dto/AttendanceDailyResponse.java` (record) | `app/response/AttendanceDailyResponse.java` (class `@Data`) | M T |
| — | — | `app/dtos/filter/EmployeeParam.java` | ✚ |
| — | — | `app/dtos/filter/TimesheetParam.java` | ✚ |

> Chuyển `record` → `class` Lombok là bắt buộc vì `record` bất biến, không có setter,
> không tương thích với `ResponsePage<T,S>` (dùng ModelMapper) và với `*Param`
> (service phải `setEnterpriseId`/`setSortField`). Trường và kiểu giữ nguyên,
> chỉ đổi cách khai báo. Nơi gọi phải đổi `dto.fullName()` → `dto.getFullName()`.

Hai `*Param` mới thay cho tham số rời rạc hiện đang truyền vào controller — trích các
tham số lọc sẵn có ra thành lớp, **không thêm bộ lọc mới**.

### 2.11 Test — 4 file

| Cũ | Mới |
|---|---|
| `payroll/domain/calc/InsuranceCalculatorTest.java` | `domain/calc/InsuranceCalculatorTest.java` |
| `payroll/domain/calc/PitCalculatorTest.java` | `domain/calc/PitCalculatorTest.java` |
| `request/domain/calc/LeaveEntitlementCalculatorTest.java` | `domain/calc/LeaveEntitlementCalculatorTest.java` |
| `timesheet/domain/calc/DailyCalculatorTest.java` | `domain/calc/DailyCalculatorTest.java` |

24 ca kiểm thử phải pass **y hệt** trước và sau. Đây là lưới an toàn chính của toàn bộ đợt này.

### 2.12 File ngoài Java

| Cũ | Mới | Hành động |
|---|---|---|
| `backend/src/` | `src/` | dời lên gốc, gỡ `<sourceDirectory>` trong `pom.xml` |
| `db/V1…V5__*.sql` | — | **xoá** (trùng hoàn toàn với bản trong resources) |
| `src/main/resources/db/migration/V1…V5__*.sql` | `services/chamcong/migrations/V1…V5__*.sql` | dời |
| — | `services/chamcong/config/dev/flyway.conf` | tạo mới |
| — | `services/chamcong/config/prod/flyway.conf` | tạo mới |
| — | `migrate.sh` | copy từ demo-service |
| `scripts/tao-database.sql` | `scripts/create-database.sql` | đổi tên |
| `scripts/kiem-tra-db.sql` | `scripts/check-db.sql` | đổi tên |
| `docs/01-kien-truc-backend.md` | `docs/01-backend-architecture.md` | đổi tên + cập nhật §2 cấu trúc package |
| `docs/02-workflows.md` | giữ nguyên tên | **không sửa nội dung** |
| `docs/workflows.html` | giữ nguyên | không sửa |
| `.idea/`, `chamcong.iml`, `target/` | — | `git rm -r --cached` + thêm vào `.gitignore` |
| `.env` | `.env.example` | gỡ khỏi git, tạo bản mẫu rỗng |
| — | `Dockerfile`, `Jenkinsfile`, `mvnw`, `mvnw.cmd`, `.mvn/wrapper/` | copy cấu trúc từ demo-service, nâng base image lên Java 21 |
| `.gitignore` | mở rộng | lấy bản demo-service + thêm `.env` |
| `postman/`, `.postman/` | giữ nguyên | demo-service không có, không có gì để chuẩn hoá |
| `CLAUDE.md` | giữ nguyên vị trí | cập nhật §9.1 (đặt tên) và §9.4 (migration) cho khớp chuẩn mới |

---

## 3. Thứ tự thực hiện

Mỗi giai đoạn kết thúc bằng một mốc kiểm chứng. **Không sang giai đoạn sau khi mốc chưa xanh.**
Mỗi giai đoạn là một commit riêng để có thể `revert` độc lập.

| GĐ | Việc | Mốc kiểm chứng |
|:-:|---|---|
| **0** | Chụp mốc: `git tag before-restructure`, chạy `mvn test` ghi lại kết quả 24 ca | 24/24 pass — con số này là chuẩn đối chiếu cho mọi giai đoạn sau |
| **1** | Dọn repo: `git rm -r --cached target .idea chamcong.iml .env`, viết `.gitignore` mới, xoá thư mục `db/` trùng | `git status` sạch, `mvn test` vẫn 24/24 |
| **2** | Dời `backend/src` → `src`, gỡ `<sourceDirectory>` trong `pom.xml` | `mvn clean test` 24/24 |
| **3** | Tạo khung package rỗng + 9 lớp hạ tầng mới (`BaseErrorMessage`, `ExceptionOm`, `ErrorMessageOm`, `BaseResponse`, `ResponsePage`, `MessageResponse`, `Auditable` cập nhật, 2 `*Param`) | `mvn compile` xanh (chưa ai dùng các lớp mới) |
| **4** | Dời **enum** (15 file) — chỉ sửa `package` + `import` | `mvn test` 24/24 |
| **5** | Dời **entity** (22 file) | `mvn test` 24/24, khởi động app kết nối DB thành công |
| **6** | Dời **repository / specification / view** (19 file) | app khởi động, `GET /api/v1/employee` trả đúng như trước |
| **7** | Dời **engine calc** (25 file) + 4 test | 24/24 pass, **kết quả từng ca giống hệt** bản ghi ở GĐ 0 |
| **8** | Tách **6 service** thành interface + impl | app khởi động, Postman collection chạy hết xanh |
| **9** | Chuyển **DTO/Response** `record` → class, tạo 2 `*Param`, sửa 3 controller | so sánh JSON request/response trước–sau: **byte-for-byte giống nhau** |
| **10** | Thay hệ thống lỗi: `ErrorMessageOm` + `ExceptionOm`, xoá `BusinessException`/`ErrorCode` | mọi mã HTTP lỗi giữ nguyên như bảng cũ |
| **11** | Migration sang `services/chamcong/`, thêm `migrate.sh`, `flyway.conf`, đặt `ddl-auto: validate` | `./migrate.sh chamcong dev` chạy sạch trên DB trống, schema khớp DB hiện tại |
| **12** | Hạ tầng: `Dockerfile`, `Jenkinsfile`, `mvnw`, `.env.example`, `finalName` | `docker compose up --build` khởi động được |
| **13** | Cập nhật `docs/01-backend-architecture.md`, `README.md`, `CLAUDE.md` §9 | tài liệu khớp cây thư mục thật |

Giai đoạn 4→7 là phần nặng nhất về số file nhưng **nhẹ nhất về rủi ro** —
IntelliJ `Refactor → Move Class` (Shift+F6 / F6) tự sửa toàn bộ `import`, không cần gõ tay.
Giai đoạn 8→10 mới là chỗ phải đọc kỹ.

---

## 4. Rủi ro & cách chặn

| Rủi ro | Mức | Cách chặn |
|---|:-:|---|
| Đổi công thức tính khi dời file | Cao nếu sửa tay | GĐ 7 chỉ được dùng *Move Class* của IDE; sau đó `git diff --stat` phải cho thấy **mỗi file calc chỉ đổi 1–5 dòng đầu** (package/import). Dòng nào khác là sai. |
| `record` → `class` làm đổi JSON trả về | Trung bình | `record` và class Lombok `@Data` sinh JSON giống nhau nếu tên trường không đổi. Chốt bằng cách lưu response JSON của mọi endpoint ở GĐ 0 rồi `diff` lại ở GĐ 9. |
| Thêm `@JsonInclude(NON_NULL)` làm mất trường null | Trung bình | Chỉ gắn `@JsonInclude` lên `*Response` **mới**; các `*Response` chuyển từ record giữ nguyên hành vi cho tới khi có xác nhận từ phía frontend. |
| `@Where(clause="deleted = false")` áp nhầm lên bảng không có cột `deleted` | Cao | Chỉ gắn sau khi migration `V6__add_deleted_column.sql` chạy xong. **Không gắn** cho `RawPunch` và `AttendanceDaily` (`CLAUDE.md` §12 cấm xoá). |
| `ddl-auto: update` → `validate` làm app không khởi động được | Trung bình | Chạy `validate` trên DB copy trước. Nếu lệch, sinh migration bù chứ không quay lại `update`. |
| Đổi `BusinessException` → `ExceptionOm` làm đổi mã HTTP | Trung bình | Lập bảng `ErrorCode` cũ → `ErrorMessageOm` + `HttpStatus` mới **trước khi** viết code, đối chiếu 1–1. |
| Mất lịch sử git khi dời file | Thấp | Dùng `git mv`, commit riêng từng giai đoạn; `git log --follow` vẫn truy được. |
| Xoá `db/` mất migration | Thấp | Đã kiểm chứng `db/` và `resources/db/migration/` chứa 5 file **trùng khớp hoàn toàn**. Vẫn nên `diff` lại trước khi xoá. |
| Layout phẳng làm 22 entity + 25 calc khó tìm | Thấp–TB | Đây là hệ quả chấp nhận của lựa chọn "phẳng tuyệt đối". Bù bằng tên class mô tả đầy đủ và bảng tra ở §8 `CONVENTIONS.md`. |

---

## 5. Cam kết "workflow không đổi" — danh sách đối chiếu

Sáu luồng trong `docs/02-workflows.md` phải cho kết quả y hệt trước và sau.
Đối chiếu theo bảng này ở GĐ 13:

| Luồng | Thành phần thực thi (sau chuẩn hoá) | Cách kiểm |
|---|---|---|
| 1. Thu thập chấm công | `RawPunch`, `RawPunchRepository`, `GeofenceValidator`, `PunchSource`, `InvalidReason` | nạp cùng một tệp punch mẫu → cùng số bản ghi hợp lệ/không hợp lệ |
| 2. Tính công một ngày | `DailyCalculator`, `PunchPairing`, `NightCalculator`, `CalcConfig`, `DailyCalcInput/Result` | 24 ca test `DailyCalculatorTest` — so từng con số |
| 3. Đơn từ & duyệt | `LeaveRequest`, `LeaveRequestDay`, `RequestStatus`, `LeaveEntitlementCalculator` | `LeaveEntitlementCalculatorTest` + tạo/duyệt một đơn qua Postman |
| 4. Chốt kỳ công | `AttendanceDaily`, `AttendanceLockedException`, `TimesheetRecalculationService` | chốt một kỳ thử, kiểm cờ khoá và lỗi khi tính lại |
| 5. Tính lương | `PitCalculator`, `InsuranceCalculator`, `TaxSetting`, `InsurancePolicy` | `PitCalculatorTest` + `InsuranceCalculatorTest` |
| 6. Phân ca | `Shift`, `ShiftBreak`, `Roster`, `Holiday` + repository tương ứng | sinh lịch một tuần cho một phòng ban, so bảng kết quả |

Không có mục nào trong bảng trên yêu cầu **sửa logic**. Mọi ô đều là "cùng class, chỗ khác".

---

## 6. Việc còn để ngỏ, cần anh chốt

| # | Câu hỏi | Khuyến nghị |
|---|---|---|
| 1 | `ChamCongApplication` có đổi thành `MainServiceApplication` không? | Đổi — bám chuẩn demo-service, rủi ro bằng 0 |
| 2 | Bỏ Flyway tự động của Spring Boot để dùng `migrate.sh` + `flyway-maven-plugin` như demo-service? | Có, nhưng giữ Flyway Spring Boot ở profile `local` để dev không phải chạy tay |
| 3 | Cột `deleted` thêm cho **những entity nào**? | Tất cả trừ `RawPunch` và `AttendanceDaily` (`CLAUDE.md` §12) — cần anh xác nhận danh sách 20 entity còn lại |
| 4 | Giữ 4 schema DB (`sys`/`org`/`att`/`pay`) hay gộp về một schema như demo-service? | **Giữ 4 schema.** Chuẩn hoá package không có lý do gì phải chạm vào schema, và gộp sẽ phải viết lại toàn bộ 5 migration |
| 5 | Có kéo thư viện `com.ommanisoft.common` từ GitLab về dùng luôn (`ExceptionOm`, `FnCommon`, `OmsHeader`) không? | Không, trừ khi anh có quyền truy cập repo đó — kế hoạch này tự khai báo lại hợp đồng tương đương trong `domain/exceptions` |
| 6 | Bao nhiêu controller/service sẽ viết mới sau đợt này? | `attendance`, `schedule`, `request`, `payroll` hiện chưa có tầng `api`/`application`. Nên chuẩn hoá xong rồi mới viết, để code mới sinh ra đã đúng chuẩn ngay |
