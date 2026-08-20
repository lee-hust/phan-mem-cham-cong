# Job theo lịch, runner sinh dữ liệu và báo cáo thống kê

Bổ sung cho `docs/01-backend-architecture.md`. Toàn bộ mã tuân theo `docs/CONVENTIONS.md`.

---

## 1. Những gì được thêm

| Thành phần | Vị trí | Vai trò |
|---|---|---|
| `SimulationService` | `domain/services` | Sinh dữ liệu chấm công mô phỏng 2.000 nhân viên × 1 năm |
| `BulkAttendanceCalculationService` | `domain/services` | Tính công hàng loạt tốc độ cao |
| `TimesheetPeriodService` | `domain/services` | Mở kỳ, tổng hợp bảng công, chốt kỳ |
| `PayrollCalculationService` | `domain/services` | Tính lương và sinh phiếu lương |
| `ReportService` | `domain/services` | Dựng thống kê 3 cấp × 2 chu kỳ |
| `JobExecutionService` | `domain/services` | Ghi nhật ký mọi lần chạy job |
| `AttendanceScheduler`<br>`ReportScheduler`<br>`MaintenanceScheduler` | `app/schedulers` ‡ | Kích hoạt theo lịch |
| `SimulationController`<br>`JobController`<br>`ReportController` | `app/controllers` | Chạy tay và tra cứu |
| `SchedulerConfig` | `config` | ShedLock + pool 4 luồng |
| `V6__scheduler_and_report.sql` | `services/chamcong/migrations` | 3 bảng mới + danh mục còn thiếu |

**35 file Java mới**, tổng 161 file. Không sửa một dòng nào trong `domain/calc` — engine tính công, thuế, bảo hiểm giữ nguyên.

### ‡ Package mở rộng thứ tư: `app/schedulers`

`CONVENTIONS.md` đã ghi nhận ba chỗ mở rộng ngoài `demo-service`. Đây là chỗ thứ tư, cùng lý do: `demo-service` không có job theo lịch nên không có chỗ nào để đặt.

Đặt ở `app/` chứ không phải `config/` là có chủ đích. `app` là tầng vỏ chứa các bộ kích hoạt nghiệp vụ: `app/controllers` kích hoạt bằng HTTP, `app/schedulers` kích hoạt bằng thời gian. Cả hai đều mỏng, đều không chứa nghiệp vụ, đều gọi xuống `domain/services`. Nhét scheduler vào `config/` sẽ trộn lẫn thứ *wiring hạ tầng* với thứ *điều phối nghiệp vụ*.

---

## 2. Lịch chạy

| Job | Cron | Giờ | Nội dung |
|---|---|---|---|
| `RealtimeCalcJob` | `0 */15 * * * *` | mỗi 15 phút | Tính công ngày hôm nay |
| `SimulationDailyJob` | `0 5 0 * * *` | 00:05 | Sinh punch mô phỏng hôm trước (chỉ khi bật cờ) |
| `DailyCalcJob` | `0 30 0 * * *` | 00:30 | Tính lại 7 ngày gần nhất |
| `MonthlyClosingJob` | `0 0 2 1 * *` | 02:00 ngày 01 | Tổng hợp bảng công + tính lương tháng trước |
| `MonthlyReportJob` | `0 30 2 1 * *` | 02:30 ngày 01 | Dựng báo cáo tháng trước, 3 cấp |
| `PartitionMaintenanceJob` | `0 0 2 1 * *` | 02:00 ngày 01 | Tạo partition `raw_punch` 3 tháng tới |
| `YearlyReportJob` | `0 0 3 1 1 *` | 03:00 ngày 01/01 | Dựng báo cáo năm vừa qua |
| `StaleJobCleanupJob` | `0 15 * * * *` | mỗi giờ | Dọn bản ghi job treo RUNNING > 6 giờ |

Sửa lịch trong `application.yml` nhánh `app.scheduler.*`. Tắt toàn bộ: `app.scheduler.enabled: false`.

**Thứ tự trong tháng là bắt buộc**: tổng hợp bảng công → tính lương → dựng báo cáo. Vì thế `MonthlyReportJob` chạy sau `MonthlyClosingJob` 30 phút. Chúng là hai job riêng chứ không gộp, để khi tính lương lỗi thì báo cáo chuyên cần vẫn dựng được.

### Chạy nhiều instance

Mỗi job mang `@SchedulerLock`, khoá lưu ở `sys.shedlock`. Không có nó thì job tính lương chạy trên ba pod sẽ sinh ba bộ phiếu lương. `usingDbTime()` bắt ShedLock lấy giờ từ PostgreSQL — lệch giờ giữa các máy chủ là nguyên nhân kinh điển làm khoá phân tán hết hiệu lực sớm.

`SchedulerConfig` đặt pool 4 luồng. Spring mặc định dùng **đúng một luồng** cho toàn bộ `@Scheduled`; job tính công cả tháng chạy 20 phút sẽ chặn mọi job còn lại.

---

## 3. Runner sinh dữ liệu

### Bật

```yaml
app:
  simulation:
    enabled: true      # MẶC ĐỊNH TẮT
```

Hoặc biến môi trường `SIMULATION_ENABLED=true` ở profile `dev`.

Cờ này chặn ở tầng service, không phải ở controller — gọi đường nào cũng bị chặn. Runner ghi hàng triệu bản ghi; bật nhầm trên môi trường thật là hỏng dữ liệu chấm công.

### Dựng trọn một năm

```
POST /api/v1/simulation/_run-year
Authorization: Bearer <token có quyền config:manage>

{ "year": 2026, "employeeTarget": 2000, "calculateAfterGenerate": true }
```

Trả **202 Accepted** ngay, chạy nền. Theo dõi:

```
GET /api/v1/job?jobName=SimulationFullYearJob
```

Sinh ra khoảng **730.000 phân ca** và **1,5–2 triệu punch**.

### Sinh một khoảng ngắn (đồng bộ)

```
POST /api/v1/simulation/_run
{ "fromDate": "2026-08-01", "toDate": "2026-08-31", "calculateAfterGenerate": true }
```

### Bộ dữ liệu trông như thế nào

Xác suất mặc định trong `app.simulation.*`, lấy theo phân bố quan sát ở doanh nghiệp sản xuất 2.000 người:

| Tham số | Mặc định | Ý nghĩa |
|---|---:|---|
| `late-probability` | 0,12 | 12% ngày công có đi muộn |
| `early-leave-probability` | 0,07 | 7% về sớm |
| `absent-probability` | 0,02 | 2% nghỉ không phép |
| `leave-probability` | 0,04 | 4% có **đơn nghỉ phép năm đã duyệt** (ghi thật vào `att.leave_request` + `leave_request_day`) |
| `overtime-probability` | 0,18 | 18% làm thêm sau ca |
| `missing-punch-probability` | 0,015 | 1,5% quên chấm một đầu |

Hai điểm khiến bộ dữ liệu dùng được thật sự:

**Mỗi nhân viên có một hệ số kỷ luật riêng** (0,5–1,5, suy ra từ `employee_id` nên cố định). Không có nó thì mọi người đi muộn như nhau và báo cáo xếp hạng trở nên vô nghĩa.

**Dữ liệu lặp lại được.** Mỗi cặp (nhân viên, ngày) có bộ sinh ngẫu nhiên gieo từ `(seed, employeeId, epochDay)`. Chạy lại cùng một ngày cho ra đúng cùng dữ liệu — cần thiết để so kết quả tính công trước và sau khi sửa engine.

**Phân ca:** nhân viên hành chính làm ca `HC` thứ Hai–thứ Sáu; công nhân xoay `CA1 → CA2 → CA3` theo tuần và nghỉ Chủ nhật, nên ai cũng có lúc làm ca đêm.

---

## 4. Vì sao có `BulkAttendanceCalculationService`

`DailyCalculationService` nạp dữ liệu cho **một** nhân viên bằng khoảng bảy câu truy vấn. Nhân với 2.000 người là 14.000 lượt đi lại database cho **mỗi ngày**; một năm là hơn 5 triệu lượt.

Bản hàng loạt nạp dữ liệu của **cả ngày** bằng đúng bảy câu, chạy engine trong bộ nhớ, rồi ghi bằng một lệnh `batchUpdate` với `ON CONFLICT DO UPDATE`.

Luật nghiệp vụ **không đổi một dòng** — vẫn gọi đúng `DailyCalculator` mà bản cũ dùng.

Một khác biệt cần biết: bản hàng loạt chọn punch theo cột `work_date`, bản cũ chọn theo cửa sổ thời gian quanh ca. Hai cách cho cùng kết quả **khi và chỉ khi** `work_date` được gán đúng lúc thu thập dữ liệu — đó đúng là mục đích của cột này ("Ngày làm việc quy chiếu — do service gán", xem `V2`). Nếu về sau có nguồn dữ liệu ghi sai `work_date` thì hai đường sẽ lệch; khi ấy phải sửa ở khâu thu thập chứ không phải ở đây.

Ngày đã khoá được bảo vệ hai lớp: lọc ra từ đầu, và thêm `WHERE att.attendance_daily.is_locked = FALSE` ngay trong `ON CONFLICT DO UPDATE` — kể cả hai job chạy chồng nhau thì dữ liệu kỳ đã chốt vẫn an toàn.

---

## 5. Bảng báo cáo

Hai bảng, mỗi bảng phục vụ **ba cấp × hai chu kỳ**, phân biệt bằng bộ bốn `(scope_type, scope_id, period_type, period_key)` — cũng chính là ràng buộc duy nhất.

| | `att.report_attendance` | `pay.report_payroll` |
|---|---|---|
| Nguồn | `att.attendance_daily` | `pay.payslip` |
| Cấp | EMPLOYEE / DEPARTMENT / COMPANY | như bên trái |
| Chu kỳ | MONTH (`2026-08`) / YEAR (`2026`) | như bên trái |

`scope_id = 0` cho cấp COMPANY — không dùng `NULL` vì trong PostgreSQL `NULL != NULL` sẽ phá ràng buộc duy nhất.

### Chỉ tiêu chuyên cần

Ngày công (`scheduled_days`, `actual_work_days`, `absent_days`, `leave_paid_days`, `leave_unpaid_days`, `holiday_days`, `weekly_rest_days`), thời lượng tính bằng **phút** (`work_minutes`, `night_minutes`), vi phạm (`late_count`, `late_minutes`, `early_leave_count`, `early_leave_minutes`, `missing_punch_count`, `violation_count`), tăng ca tách bốn loại, và bốn tỷ lệ dẫn xuất (`attendance_rate`, `late_rate`, `absence_rate`, `avg_late_minutes`).

Tỷ lệ được **tính sẵn và lưu**. Để tính lúc đọc thì mỗi lần xếp hạng phòng ban lại phải quét toàn bộ bảng, trong khi con số đó không đổi sau khi chốt kỳ.

### Chỉ tiêu lương

Ngoài các số tổng còn có `avg_net`, `min_net`, `max_net`, `median_net` và `total_employer_cost` (gross + phần bảo hiểm doanh nghiệp đóng). Chỉ nhìn tổng quỹ lương không thấy được mức lương trải ra sao — mà đó mới là thứ ban giám đốc hỏi.

### Hai điểm về tính đúng

**Báo cáo năm tính thẳng từ bảng công**, không cộng lại 12 dòng báo cáo tháng. Cộng lại sẽ sai ở `employee_count` (một người làm cả năm bị đếm 12 lần) và sai ở mọi tỷ lệ.

**Idempotent**: mỗi lần chạy đều xoá sạch chu kỳ rồi ghi lại. Chạy bao nhiêu lần cũng cho cùng kết quả, không bao giờ sinh dòng trùng.

---

## 6. API

### Tra cứu báo cáo (chỉ đọc, số liệu đã dựng sẵn)

```
GET /api/v1/report/attendance?periodKey=2026-08&scopeType=DEPARTMENT
GET /api/v1/report/payroll?periodKey=2026&scopeType=COMPANY
GET /api/v1/report/attendance/company/2026-08
GET /api/v1/report/payroll/company/2026
GET /api/v1/report/attendance/department/2026-08
GET /api/v1/report/attendance/late-ranking/2026-08
```

Tham số lọc: `keyword`, `scopeType`, `periodType`, `periodKey`, `departmentId`, `page`, `size`, `sort`.

### Chạy tay job

```
POST /api/v1/job/_recalculate-attendance   { "from": "2026-08-01", "to": "2026-08-31" }
POST /api/v1/job/_build-timesheet-summary  { "year": 2026, "month": 8 }
POST /api/v1/job/_calculate-payroll        { "year": 2026, "month": 8 }
POST /api/v1/job/_lock-timesheet-period    { "year": 2026, "month": 8 }
POST /api/v1/job/_build-report             { "year": 2026, "month": 8 }
POST /api/v1/job/_build-report             { "year": 2026 }
```

Mọi endpoint gọi đúng service mà scheduler gọi, nên **chạy tay và chạy tự động không bao giờ cho kết quả khác nhau**.

Chạy trọn chuỗi một tháng bằng một lệnh:

```
POST /api/v1/job/_run-month-pipeline       { "year": 2026, "month": 8 }
```
→ tính công → tổng hợp bảng công → tính lương → dựng cả hai báo cáo.

### Nhật ký job

```
GET /api/v1/job?jobName=DailyCalcJob&status=FAILED
GET /api/v1/job/{id}
```

Mọi job ghi vào `sys.job_execution`: số bản ghi xử lý, số lỗi, thời lượng, thông điệp.

---

## 7. Thứ tự chạy thử

```
1. ./migrate.sh chamcong dev                  # chạy V6
2. Bật app.simulation.enabled = true
3. POST /api/v1/simulation/_run-year          { "year": 2026, "employeeTarget": 2000 }
4. Chờ, theo dõi GET /api/v1/job
5. POST /api/v1/job/_run-month-pipeline       { "year": 2026, "month": 1 }
   … lặp cho 12 tháng …
6. POST /api/v1/job/_build-report             { "year": 2026 }
7. GET  /api/v1/report/attendance/company/2026
```

Muốn thử nhanh trước khi chạy cả năm: bước 3 thay bằng
`POST /_run { "fromDate": "2026-08-01", "toDate": "2026-08-07" }`.

---

## 8. Kiểm chứng đã chạy

Máy không có Maven nên **chưa biên dịch**. Đã chạy kiểm tra tĩnh trên toàn bộ 161 file:

| Kiểm tra | Kết quả |
|---|---|
| `package` khớp đường dẫn thư mục | 161/161 ✅ |
| Tên type khớp tên file, ngoặc cân bằng, không file bị cắt | ✅ |
| Mọi `import vn.cty.chamcong.*` trỏ tới lớp có thật | ✅ 0 import chết |
| Mọi lớp nội bộ được dùng đều có import | ✅ |
| `domain/calc` không import Spring / JPA | ✅ 0 vi phạm |
| **11 lệnh `INSERT` trên 11 bảng — từng cột đối chiếu schema** | ✅ 0 cột sai |
| **56 tên cột đọc qua `rs.getXxx()` đều có trong SQL tương ứng** | ✅ |
| **Mọi giá trị chuỗi hợp lệ với ràng buộc `CHECK`** | ✅ 10 nhóm |
| Số `?` khớp số phần tử mảng tham số | ✅ 33/33 (payslip) |
| Số cột `INSERT` khớp số biểu thức `SELECT` | ✅ 42/42, 38/38 |

**Việc cần làm để chốt:** chạy `mvn clean test` — 24 ca kiểm thử engine phải pass y hệt trước, vì đợt này không đụng vào `domain/calc`.

---

## 9. Điểm cần biết trước khi dùng thật

**Tính lương hiện bỏ trống thưởng, tạm ứng và khấu trừ khác** (đặt bằng 0). Cấu trúc đã có chỗ trong `pay.payslip`; nối vào khi có nghiệp vụ nhập liệu.

**`V6` seed 10 phòng ban và 10 chức danh mẫu** vì `V4` bỏ sót. Nếu doanh nghiệp đã có danh mục thật thì `ON CONFLICT DO NOTHING` sẽ không đụng gì, nhưng nên rà lại `org.department.tree_path` cho khớp cây tổ chức thật — báo cáo theo phòng ban dựa vào cột này.

**Phần tiền làm thêm được miễn thuế** tách riêng thành `taxFreeOvertimePremium`. Luật chỉ miễn phần **trả cao hơn** đơn giá giờ ngày thường: làm thêm ngày thường hưởng 150% thì 100% vẫn chịu thuế, chỉ 50% chênh lệch được miễn. Đây là chỗ dễ tính sai nhất trong bảng lương; tính nhầm thành miễn toàn bộ sẽ khai thiếu thuế cho mọi nhân viên có tăng ca.

---

## 10. Bảy lỗi phát hiện khi review và đã sửa

Đợt review sau khi viết xong tìm ra bảy lỗi. Ghi lại đây vì phần lớn thuộc loại **mã vẫn biên dịch, job vẫn báo SUCCESS, chỉ có số liệu là sai** — kiểm tra tĩnh không thể bắt được.

| # | Lỗi | Hệ quả trước khi sửa | Cách sửa |
|---|---|---|---|
| 1 | Runner không sinh đơn nghỉ, chỉ bỏ qua punch | Thống kê "xin nghỉ" vĩnh viễn bằng 0; ~30.000 ngày bị ghi **vắng không phép** thay vì nghỉ có đơn; `paid_leave_days` sai kéo theo lương sai | Ghi thật vào `att.leave_request` + `leave_request_day` bằng một CTE ghi dữ liệu (`INSERT … RETURNING` trong `WITH`), giữ được ghi theo lô |
| 2 | OT ngày nghỉ tuần đòi `shift != null` trong khi ngày nghỉ tuần được định nghĩa bằng chính `shift == null` | `ot_weekly_rest_minutes` luôn bằng 0 ở cả ba bảng — mất khoản OT hưởng 200% | Tách `baseShift()` (ca sẽ làm, luôn khác null) khỏi `isWeeklyRest()` (hôm đó có nghỉ không) |
| 3 | Báo cáo phòng ban dùng `INNER JOIN org.department` | Nhân viên chưa có phòng ban bị loại lặng lẽ; tổng công ty ≠ tổng các phòng ban | `LEFT JOIN` + gom vào nhóm `scope_id = 0` tên "(Chưa phân phòng ban)" |
| 4 | `calculateRange` gọi `calculateDay` qua `this` | `@Transactional` bị vô hiệu do self-invocation — đúng cái bẫy dự án đã ghi chú ở `TimesheetRecalculationService` | Dùng `TransactionTemplate` với `REQUIRES_NEW`, mỗi ngày một transaction thật |
| 5 | `MonthlyClosingJob` tổng hợp mà không tính công trước | Ứng dụng ngừng vài ngày giữa tháng là kỳ chốt bằng số liệu thiếu, mọi job vẫn báo SUCCESS | Tính lại cả tháng trước khi tổng hợp; số ngày lỗi báo vào `error_count` |
| 6 | `resolveShift` trả `null` khi thiếu mã ca `HC` | Toàn bộ nhân viên hành chính bị đánh dấu nghỉ tuần suốt cả năm, không một cảnh báo | `loadShifts()` kiểm tra đủ `HC`, `CA1`, `CA2`, `CA3`, thiếu thì dừng ngay |
| 7 | `StaleJobCleanupJob` không ghi nhật ký | Vi phạm chính quy tắc "mọi job bắt buộc ghi `sys.job_execution`" | Bọc trong `jobExecutionService.run` như các job khác |

Sửa kèm bốn mục nhỏ: `rosterCount` đếm theo số dòng đã gửi (mảng kết quả `batchUpdate` có thể trả `SUCCESS_NO_INFO`); `app.simulation.batch-size` giờ thật sự có tác dụng; bỏ hai khoá cấu hình chết `lock-at-most-minutes` / `lock-at-least-seconds` (`@SchedulerLock` cần hằng số biên dịch nên không đọc được từ cấu hình); gỡ 8 dòng seed `sys.config` nhóm `SIMULATION` bằng **`V7`** vì không nơi nào đọc — để cấu hình ở hai nơi thì sớm muộn hai nơi sẽ lệch.

> **Bài học phải trả giá:** lần đầu tôi gỡ bằng cách sửa thẳng `V6`. Nhưng `V6` đã chạy trên database, nên checksum lệch và Flyway chặn ứng dụng khởi động:
>
> ```
> Migration checksum mismatch for migration version 6
> -> Applied to database : -1569614629
> -> Resolved locally    : 929117389
> ```
>
> **Migration đã áp dụng là bất biến.** Muốn đổi thì thêm file mới — đúng quy tắc mà `MIGRATION-PLAN.md` mục 6.3 đã ghi. Cách chữa: khôi phục `V6` về đúng từng byte (kiểm chứng bằng cách tự tính lại CRC32 theo thuật toán của Flyway cho khớp `-1569614629`), rồi đưa lệnh `DELETE` sang `V7`. Nếu không khôi phục được nguyên trạng thì phải chạy `mvn flyway:repair -P dev` để cập nhật checksum trong `sys.flyway_schema_history`.

### Còn lại chưa xử lý

Partition `att.raw_punch` chỉ được tạo sẵn cho **2026–2027** (trong `V2`). Chạy mô phỏng cho năm ngoài khoảng đó vẫn ghi được nhưng rơi vào partition mặc định và truy vấn sẽ chậm dần. `PartitionMaintenanceJob` chỉ tạo partition cho tương lai, không tạo cho quá khứ — nếu cần mô phỏng năm cũ thì gọi tay `SELECT att.create_raw_punch_partition(2025, 1);` cho từng tháng.
