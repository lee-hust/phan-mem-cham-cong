# CLAUDE.md — Phần mềm chấm công

Tài liệu luật xử lý và quy ước kỹ thuật của dự án. Mọi thay đổi code phải tuân thủ file này.
Khi luật nghiệp vụ thay đổi, **sửa file này trước, sửa code sau**.

- Stack: Java 21 · Spring Boot 3.5 · PostgreSQL 16 (`chamcong`) · Flyway · ShedLock 6.9 · IntelliJ IDEA 2026.2.1
- Kiến trúc: layer-first phẳng theo chuẩn demo-service (xem `docs/CONVENTIONS.md`) — chi tiết `docs/01-backend-architecture.md`
- Sơ đồ luồng: `docs/02-workflows.md` (bản render `docs/workflows.html`)
- Job theo lịch, runner sinh dữ liệu, báo cáo: **mục 13** và `docs/03-jobs-and-reports.md`
- Schema: `services/chamcong/migrations/V1..V7__*.sql` — Maven đóng gói vào classpath `db/migration`
- Lịch sử tái cấu trúc: `docs/MIGRATION-PLAN.md`, `docs/RESTRUCTURE-REPORT.md`

---

## 0. Bảy nguyên tắc bất di bất dịch

1. **`att.raw_punch` là APPEND-ONLY.** Không bao giờ UPDATE hay DELETE. Sai thì đánh dấu
   `is_valid = false`, thiếu thì bù bằng `adjustment_request` được duyệt.
2. **Tính công là idempotent.** `calculate(employeeId, date)` chạy N lần cho ra kết quả giống hệt,
   suy ra hoàn toàn từ `raw_punch + roster + holiday + đơn từ APPROVED`. Không có trạng thái ẩn.
3. **Đơn vị thời gian nội bộ là PHÚT (int).** Không dùng giờ thập phân trong tính toán;
   chỉ đổi sang giờ ở tầng hiển thị/xuất báo cáo.
4. **Tiền là `BigDecimal`.** Cấm `double`/`float` cho mọi giá trị tiền tệ.
5. **Không hardcode hằng số nghiệp vụ.** Mọi ngưỡng, tỷ lệ, hệ số nằm ở `sys.config`,
   `att.ot_rate_config`, `att.ot_quota_config`, `pay.tax_bracket`, `pay.insurance_policy`.
6. **Dữ liệu đã khoá thì bất khả xâm phạm.** `attendance_daily.is_locked = true` → mọi thao tác
   ghi bị chặn ở tầng service, không chỉ ở UI.
7. **Mọi hành động nhạy cảm phải có audit.** Duyệt, từ chối, chốt kỳ, mở khoá, sửa công,
   tính lại lương → ghi `sys.audit_log` kèm lý do.

---

## 1. Quy ước thời gian

| Khái niệm | Quy ước |
|---|---|
| Múi giờ hệ thống | `Asia/Ho_Chi_Minh` (UTC+7) |
| Lưu trong DB | `TIMESTAMPTZ` cho mọi mốc thời gian tuyệt đối; `DATE` cho ngày làm việc; `TIME` cho giờ ca |
| Java | `OffsetDateTime` / `Instant` cho mốc; `LocalDate` cho `work_date`; `LocalTime` cho giờ ca |
| API | ISO-8601 có offset: `2026-08-19T08:03:12+07:00` |
| Ngày làm việc (`work_date`) | Ngày **bắt đầu ca**, không phải ngày lịch của punch |

**Luật gán `work_date` (quan trọng nhất khi có ca đêm)**

```
Nếu ca của ngày D có cross_midnight = true (VD 22:00 D → 06:00 D+1):
    punch trong [D 22:00 − check_in_window_before, D+1 06:00 + check_out_window_after]
    → work_date = D
Ngược lại:
    work_date = ngày lịch của punch
```

Khi một punch nằm trong cửa sổ của **hai** ca (ca đêm hôm trước và ca sáng hôm nay),
gán cho ca có `|punch_time − expected_in|` nhỏ hơn. Nếu vẫn hoà, ưu tiên ca sớm hơn.

---

## 2. Luật xử lý dữ liệu chấm công (ingest)

### 2.1 Chống trùng lặp

```
dedupe_hash = SHA256(employee_id | device_id | epochSecond(punch_time) | source)
INSERT ... ON CONFLICT (punch_time, dedupe_hash) DO NOTHING
```

Ngoài ra, hai punch của cùng nhân viên cách nhau **< `attendance.duplicate_window_seconds`
(mặc định 60 giây)** được coi là một; punch sau bị bỏ qua khi ghép cặp (vẫn lưu trong `raw_punch`).

### 2.2 Điều kiện hợp lệ

| Kiểm tra | Điều kiện | `invalid_reason` khi vi phạm |
|---|---|---|
| Ánh xạ nhân viên | tìm được `employee_id` từ `enroll_no` + `device_id` | `UNKNOWN_ENROLL` |
| Thời gian tương lai | `punch_time <= now() + 5 phút` | `FUTURE_TIME` |
| Thời gian quá cũ | `punch_time >= now() − 90 ngày` | `TOO_OLD` |
| Nhân viên còn làm việc | `punch_time` trong `[hire_date, resign_date]` | `NOT_EMPLOYED` |
| GPS — giả lập vị trí | `is_mock_location = false` | `MOCK_LOCATION` |
| GPS — sai số | `accuracy_m <= mobile.max_accuracy_m` (100m) | `LOW_ACCURACY` |
| GPS — phạm vi | `distance_m <= branch.geofence_radius_m` | `OUT_OF_GEOFENCE` |
| Ảnh selfie | có `photo_url` nếu `mobile.require_photo = true` | `MISSING_PHOTO` |

Punch `is_valid = false` **vẫn được lưu** để truy vết, nhưng bị loại khỏi phép tính công.
Riêng `OUT_OF_GEOFENCE` sinh thông báo cho nhân viên: "Bạn chấm công ngoài phạm vi cho phép,
vui lòng tạo đơn giải trình".

### 2.3 Import Excel

- Chặn upload trùng bằng `file_checksum` (SHA-256).
- Chạy 2 pha: **validate toàn bộ** → hiển thị số dòng lỗi → mới cho phép **import**.
- Import trong một transaction theo batch 500 dòng; lỗi ở dòng nào chỉ bỏ dòng đó,
  ghi vào file báo lỗi (`error_report_url`), không rollback cả batch.
- Cột bắt buộc: `Mã NV | Ngày giờ chấm | Loại (IN/OUT/AUTO) | Ghi chú`.

---

## 3. Luật ghép cặp punch và tính công ngày

### 3.1 Ghép cặp (`attendance.pair_strategy`)

| Chiến lược | Cách làm | Dùng khi |
|---|---|---|
| `FIRST_LAST` (mặc định) | punch sớm nhất = CHECK_IN, muộn nhất = CHECK_OUT, còn lại IGNORED | văn phòng, 1 lần vào 1 lần ra |
| `PAIRWISE` | ghép lần lượt 1-2, 3-4, ... cộng dồn các đoạn | nhà máy có ra vào nhiều lần trong ca |

Chỉ lấy punch `is_valid = true` nằm trong cửa sổ ca:
`[expected_in − check_in_window_before, expected_out + check_out_window_after]`.

Mọi punch được dùng (và bị bỏ) đều ghi vào `att.attendance_daily_punch` với `punch_role`
để giải trình khi nhân viên thắc mắc.

### 3.2 Công thức tính (đơn vị: phút)

```
work_minutes        = |[check_in, check_out] ∩ [expected_in, expected_out]|
                      − tổng khoảng break có is_paid = false nằm trong phần giao

night_minutes       = |[check_in, check_out] ∩ [22:00, 06:00 hôm sau]|
absent_minutes      = max(0, standard_work_minutes − work_minutes − leave_minutes)
```

**Đi muộn / về sớm** — mốc kỳ vọng phải lùi theo phần nghỉ phép đã duyệt, và khoảng đối chiếu
phải loại phần rơi vào giờ nghỉ giữa ca:

```
eff_expected_in  = expected_in,  lùi tới cuối mọi khoảng nghỉ phép phủ đầu ca
eff_expected_out = expected_out, tiến tới đầu mọi khoảng nghỉ phép phủ cuối ca

late_minutes        = max(0, |[eff_expected_in, check_in]  \ các khoảng break| − late_grace)
early_leave_minutes = max(0, |[check_out, eff_expected_out] \ các khoảng break| − early_grace)
```

Không có bước này thì người nghỉ phép buổi sáng, vào làm lúc 13:00 sẽ bị tính đi muộn 295 phút.

**Lưu ý về `grace`**: dung sai chỉ dùng để **quyết định có ghi nhận vi phạm hay không**.
Nếu đi muộn 3 phút với `late_grace_minutes = 5` thì `late_minutes = 0` và `status = NORMAL`,
nhưng `work_minutes` vẫn tính theo giờ vào **thực tế** (mất 3 phút công).

### 3.3 Quy đổi ngày công (`work_day_value`)

Quy đổi dựa trên **số phút làm việc thực tế**, KHÔNG cộng phút nghỉ phép vào:

```
work_minutes >= shift.min_minutes_full_day  → work_day_value = 1.00
work_minutes >= shift.min_minutes_half_day  → work_day_value = 0.50
còn lại                                     → work_day_value = 0.00

leave_day_value = tổng day_fraction của các đơn nghỉ đã duyệt (tối đa 1.00)
paid_day_value  = min(1.00, work_day_value + leave_day_value)
```

Lý do tách đôi: nghỉ nửa ngày sáng rồi làm nửa ngày chiều phải ra
`work_day_value = 0.5` + `leave_day_value = 0.5`. Nếu cộng phút nghỉ vào rồi mới quy đổi thì
work_day_value sẽ thành 1.00 và ngày đó bị tính thành 1,5 công.

Ca hành chính chuẩn: `min_minutes_full_day = 420` (7h), `min_minutes_half_day = 180` (3h).

### 3.4 Bảng trạng thái `attendance_daily.status`

| status | Điều kiện |
|---|---|
| `NORMAL` | đủ cặp punch, `late_minutes = 0`, `early_leave_minutes = 0` |
| `LATE` | `late_minutes > 0` |
| `EARLY_LEAVE` | `early_leave_minutes > 0` |
| `LATE_AND_EARLY` | cả hai |
| `MISSING_PUNCH` | thiếu check-in hoặc check-out, ngày làm việc |
| `ABSENT` | ngày làm việc, không có punch hợp lệ, không có đơn nghỉ |
| `ON_LEAVE` | có `leave_request_day` APPROVED phủ cả ngày |
| `BUSINESS_TRIP` | có `business_trip_request` APPROVED, `count_as_work = true` |
| `DAY_OFF` | `roster.is_day_off = true`, không đi làm |
| `HOLIDAY` | ngày trùng `att.holiday`, không đi làm |

`has_violation = true` khi status ∈ {`LATE`, `EARLY_LEAVE`, `LATE_AND_EARLY`, `MISSING_PUNCH`, `ABSENT`}.

### 3.5 Xử lý thiếu punch

Theo `attendance.missing_punch_policy`:

- `FLAG` (mặc định): `status = MISSING_PUNCH`, `work_minutes = 0`, chờ nhân viên giải trình.
  Nếu quá hạn `timesheet.confirm_deadline_days` mà không giải trình → chuyển `ABSENT` khi chốt kỳ.
- `ABSENT`: tính vắng ngay.

**Không được** tự suy diễn giờ ra bằng `expected_out` khi thiếu punch — đó là gian lận dữ liệu.

---

## 4. Luật tăng ca (OT)

### 4.1 Phân loại theo loại ngày

| `day_type` | Cột nhận giờ | Hệ số (Điều 98 BLLĐ 2019) |
|---|---|---|
| `WORKING` | `ot_weekday_minutes` | **150%** |
| `WEEKLY_REST` | `ot_weekly_rest_minutes` | **200%** |
| `HOLIDAY` / ngày nghỉ có hưởng lương | `ot_holiday_minutes` | **300%** |

Cộng thêm:
- Làm việc vào ban đêm (22:00–06:00): **+30%** đơn giá tiền lương (Điều 98.2) → `night_minutes`.
- Làm **thêm giờ** vào ban đêm: **+20%** đơn giá tiền lương của công việc làm ban ngày
  (Điều 98.3) → `ot_night_minutes`, cộng dồn với hệ số ở bảng trên.

### 4.2 Xác định phút OT

```
day_type = WORKING:
    ot = phần [check_in, check_out] nằm NGOÀI [expected_in, expected_out]
         chỉ tính phía được phép (allow_ot_before / allow_ot_after)
         bỏ nếu < shift.ot_min_minutes (mặc định 30 phút)

day_type ∈ {WEEKLY_REST, HOLIDAY, DAY_OFF}:
    ot = toàn bộ work_minutes
```

Nếu `shift.ot_require_request = true` (mặc định):
```
ot_được_tính = min(ot_thực_tế, tổng approved_minutes của overtime_request APPROVED cùng ngày)
```
Không có đơn OT được duyệt → `ot = 0`, ghi note "Không có đơn tăng ca".

### 4.3 Làm tròn

Theo `attendance.rounding_minutes` và `attendance.rounding_mode` (mặc định 1 phút / `FLOOR`).
Nếu công ty cấu hình làm tròn 15 phút với mode `FLOOR`: OT 47 phút → 45 phút.
**Luôn làm tròn xuống** để không trả thừa; nếu công ty muốn có lợi cho nhân viên thì đổi sang `CEIL`.

### 4.4 Giới hạn giờ làm thêm (Điều 107 BLLĐ 2019 · NĐ 145/2020)

| Phạm vi | Giới hạn | `is_hard_limit` |
|---|---|---|
| Ngày | ≤ 50% số giờ làm bình thường trong ngày (4h với ca 8h); tổng làm bình thường + OT ≤ 12h | chặn |
| Tháng | ≤ 40 giờ | chặn |
| Năm | ≤ 200 giờ (một số ngành nghề đặc thù được tới 300 giờ) | chặn |

Kiểm tra tại **hai thời điểm**: khi submit `overtime_request` (chặn tạo) và khi tính công
(cảnh báo nếu thực tế vượt). Vượt giới hạn năm → chặn tạo đơn và thông báo HR.

---

## 5. Luật nghỉ phép

### 5.1 Quỹ phép năm (Điều 113, 114 BLLĐ 2019)

```
entitled_days = leave.annual_base_days (12)
              + floor(số_năm_làm_việc / leave.seniority_step_years (5))    // phép thâm niên
```

**Prorate cho người vào giữa năm** (Điều 66 NĐ 145/2020):
```
entitled_days = round_half_up(số_tháng_làm_việc_trong_năm × entitled_days_đầy_đủ / 12, 1 chữ số thập phân)
```
Tháng làm việc tính theo quy tắc: làm ≥ 50% số ngày làm việc của tháng thì tính tròn 1 tháng.

Người nghỉ việc giữa năm: quy đổi tương tự, phép chưa dùng được **thanh toán bằng tiền**
theo lương của hợp đồng tại thời điểm nghỉ việc.

### 5.2 Phép chuyển sang năm sau

- Tối đa `leave.carry_over_max_days` (mặc định 5 ngày).
- Hết hạn cuối tháng `leave.carry_over_expire_month` (mặc định tháng 3) năm sau.
- Thứ tự trừ khi nghỉ: **phép chuyển sang trước, phép năm hiện tại sau**.

### 5.3 Quy tắc trừ quỹ (rất dễ sai — đọc kỹ)

```
submit()   → pending_days += n     (giữ chỗ, chống 2 đơn cùng lúc vượt quỹ)
approve()  → pending_days -= n ; used_days += n
reject()   → pending_days -= n
recall()   → pending_days -= n
cancel()   → used_days    -= n     (chỉ khi kỳ công chưa LOCKED)
```

`remaining_days` là cột GENERATED, **không bao giờ UPDATE trực tiếp**.
Cập nhật `leave_balance` phải dùng optimistic lock (`@Version`) + retry tối đa 3 lần.

### 5.4 Validate khi tạo đơn nghỉ

| Kiểm tra | Lỗi |
|---|---|
| `remaining_days >= total_days` (với loại trừ quỹ) | `LEAVE_BALANCE_EXCEEDED` |
| Không trùng đơn nghỉ khác đã APPROVED/PENDING | `LEAVE_OVERLAP` |
| Đủ `min_advance_days` (trừ khi `allow_backdate`) | `LEAVE_ADVANCE_REQUIRED` |
| Có file đính kèm nếu `require_attachment` | `ATTACHMENT_REQUIRED` |
| Giới tính khớp `gender_restriction` | `LEAVE_GENDER_MISMATCH` |
| Ngày nghỉ không thuộc kỳ công đã LOCKED | `PERIOD_LOCKED` |
| `total_days <= max_days_per_request` | `LEAVE_EXCEED_PER_REQUEST` |

### 5.5 Bung đơn ra từng ngày

Khi tạo đơn, sinh `leave_request_day` cho từng ngày trong khoảng, **loại bỏ**:
- ngày trùng `att.holiday`,
- ngày có `roster.is_day_off = true`.

`total_days` = tổng `day_fraction` của các dòng còn lại. Nửa ngày = `0.50`.
Nghỉ từ chiều thứ 6 đến sáng thứ 2 = 0.5 + 0.5 = **1.0 ngày**, không phải 3 ngày.

### 5.6 Nghỉ việc riêng có hưởng lương (Điều 115 BLLĐ 2019)

| Trường hợp | Số ngày |
|---|---|
| Kết hôn | 3 ngày |
| Con đẻ/con nuôi kết hôn | 1 ngày |
| Cha/mẹ (cả hai bên), vợ/chồng, con mất | 3 ngày |
| Ông bà, anh chị em ruột mất; cha mẹ/anh chị em ruột kết hôn | 1 ngày (không hưởng lương) |

---

## 6. Luật duyệt đơn

1. Chọn `approval_flow` khớp `request_type` + `condition_expr`, `priority` **nhỏ nhất**.
   Không có flow nào khớp → dùng flow mặc định của loại đơn; vẫn không có → giao `ROLE_HR`.
2. Sinh `approval_task` **từng bước một**, không sinh sẵn toàn bộ (người duyệt bước 2 có thể
   thay đổi giữa chừng).
3. `skip_if_self = true` và người duyệt trùng người tạo đơn → `status = SKIPPED`, sang bước sau.
4. Không resolve được người duyệt → leo lên cấp quản lý kế tiếp theo `department.tree_path`;
   hết cấp → `ROLE_HR`.
5. Bất kỳ bước nào REJECT → toàn bộ đơn `REJECTED` ngay, các task còn lại `CANCELLED`.
6. Quá `sla_hours` → `ApprovalSlaJob` nhắc; quá 2× SLA → leo lên cấp trên (`ESCALATED`).
7. Duyệt xong bước cuối → cập nhật trạng thái đơn, phát `sys.outbox_event`,
   **tính lại công** các ngày bị ảnh hưởng.
8. Uỷ quyền (`delegate`): tạo bản ghi mới `delegated_to_id`, người được uỷ quyền
   có toàn quyền quyết định, audit ghi cả hai.

---

## 7. Luật kỳ công và chốt kỳ

- `period_code` định dạng `YYYY-MM`. Kỳ công có thể lệch tháng dương lịch theo
  `timesheet.cutoff_day` (VD cutoff = 25 → kỳ `2026-08` là 26/07 → 25/08).
- `standard_work_days` theo `timesheet.standard_days_mode`:
  - `ACTUAL`: đếm số ngày có ca trong `roster` của kỳ (chính xác hơn),
  - `FIXED_26`: cố định 26 ngày.
- Chuyển trạng thái: `OPEN → CALCULATING → REVIEW → LOCKED → CLOSED`.
- **Chỉ được LOCK khi**: không còn đơn `PENDING` trong kỳ, và mọi `MISSING_PUNCH`
  đã được giải trình hoặc chuyển `ABSENT`.
- LOCK → set `is_locked = true` cho toàn bộ `attendance_daily` trong kỳ. Sau đó
  mọi thao tác ghi lên công, roster, đơn từ của kỳ đều bị chặn.
- UNLOCK chỉ `ROLE_ADMIN`, **bắt buộc nhập lý do**, ghi `sys.audit_log` action `UNLOCK`.
  Nếu kỳ lương tương ứng đã `PAID` thì cấm unlock hoàn toàn — phải điều chỉnh ở kỳ sau.

---

## 8. Luật tính lương

### 8.1 Thứ tự tính (không được đảo)

```
① Lương theo ngày công
   = base_salary × salary_rate ÷ standard_work_days × (actual_work_days + paid_leave_days)

② Đơn giá giờ
   = base_salary ÷ standard_work_days ÷ 8

③ Tiền làm thêm
   = ②× [ ot_weekday_h  × 1.5
        + ot_weekly_rest_h × 2.0
        + ot_holiday_h  × 3.0
        + night_h       × 0.3
        + ot_night_h    × 0.2 ]

④ Phụ cấp: cộng employee_salary_component đang hiệu lực
   (nhân actual_work_days ÷ standard_work_days nếu prorate_by_workday = true)

⑤ GROSS = ① + ③ + ④ + thưởng

⑥ Bảo hiểm
   căn cứ đóng = min(contract.insurance_salary, trần)
       trần BHXH/BHYT = 20 × payroll.reference_salary
       trần BHTN      = 20 × lương tối thiểu vùng của chi nhánh
   NLĐ đóng   = căn cứ × (BHXH 8% + BHYT 1,5% + BHTN 1%)  = 10,5%
   Cty đóng   = căn cứ × (BHXH 17% + TNLĐ 0,5% + BHYT 3% + BHTN 1%) = 21,5%

⑦ Thu nhập chịu thuế = GROSS − các khoản miễn thuế
   Miễn thuế gồm: phần tiền OT/làm đêm TRẢ CAO HƠN đơn giá giờ ngày thường
                  (chỉ phần chênh lệch được miễn, phần bằng lương thường vẫn chịu thuế),
                  phụ cấp ăn ca trong hạn mức (tax_free_limit),
                  các khoản có is_taxable = false

⑧ Thu nhập tính thuế = ⑦ − bảo hiểm NLĐ đóng
                        − giảm trừ bản thân (pay.tax_setting.personal_deduction)
                        − giảm trừ người phụ thuộc × số NPT đang hiệu lực

⑨ Thuế TNCN: biểu luỹ tiến từng phần, dùng số trừ nhanh
   thuế = ⑧ × rate − quick_deduction   (chọn bậc chứa ⑧, theo effective_from ≤ ngày kỳ lương)
   Nếu ⑧ ≤ 0 → thuế = 0

⑩ NET = GROSS − bảo hiểm NLĐ − thuế TNCN − đoàn phí − tạm ứng − khấu trừ khác
```

### 8.2 Tham số pháp lý hiện hành (2026)

| Tham số | Giá trị | Căn cứ |
|---|---|---|
| Giảm trừ bản thân | 15.500.000 đ/tháng | Nghị quyết 110/2025/UBTVQH15, từ kỳ tính thuế 2026 |
| Giảm trừ người phụ thuộc | 6.200.000 đ/tháng | như trên |
| Biểu thuế TNCN | **5 bậc**: ≤10tr 5% · 10–30tr 10% · 30–60tr 20% · 60–100tr 30% · >100tr 35% | Điều 9 Luật Thuế TNCN 2025 |
| Số trừ nhanh 5 bậc | 0 · 0,5tr · 3,5tr · 9,5tr · 14,5tr | suy ra từ biểu thuế |
| Bảo hiểm NLĐ / NSDLĐ | 10,5% / 21,5% | Luật BHXH 2024 và văn bản liên quan |
| Trần đóng BHXH, BHYT | 20 × mức tham chiếu (2.340.000 đ) = 46.800.000 đ | |
| Lương tối thiểu vùng I–IV | 5.310.000 / 4.730.000 / 4.140.000 / 3.700.000 đ | Nghị định 293/2025/NĐ-CP, từ 01/01/2026 |
| Lương tối thiểu giờ I–IV | 25.500 / 22.700 / 20.000 / 17.800 đ | như trên |

Các con số này nằm trong `V4__seed_master_data.sql` với cột `effective_from`.
**Khi có văn bản mới: INSERT dòng mới với `effective_from` mới, KHÔNG sửa dòng cũ** — nếu không
sẽ không tính lại được lương kỳ quá khứ.

### 8.3 Quy tắc làm tròn tiền

- Tính toán trung gian: giữ nguyên `BigDecimal`, scale 4, `RoundingMode.HALF_UP`.
- Kết quả cuối mỗi dòng `payslip_detail`: làm tròn đến **đồng** (`scale = 0`, `HALF_UP`).
- `net_income`: làm tròn đến bội số `payroll.rounding_unit` (mặc định 1.000 đ), `HALF_UP`.
- Bất biến kiểm tra sau khi tính: `GROSS − Σdeduction = NET` (sai lệch cho phép 0 đồng).

### 8.4 Điều kiện tiền đề

Chỉ được tính lương khi `timesheet_period.status = 'LOCKED'`.
Kỳ lương đã `PAID` không được tính lại — sai sót phải điều chỉnh ở kỳ kế tiếp
bằng khoản `ADJUST_PREV_PERIOD`.

---

## 9. Quy ước code

### 9.1 Đặt tên

| Đối tượng | Quy ước | Ví dụ |
|---|---|---|
| Bảng, cột DB | `snake_case`, tiếng Anh | `attendance_daily`, `late_minutes` |
| Entity | `PascalCase` số ít | `AttendanceDaily` |
| Repository | `<Entity>Repository` | `AttendanceDailyRepository` |
| Service | interface `<Nghiệp vụ>Service` + lớp `<Nghiệp vụ>ServiceImpl` mang `@Service` | `DailyCalculationService` / `DailyCalculationServiceImpl` |
| Payload vào | `<X>Dto`, đặt ở `app/dtos` | `EmployeeCreateDto` |
| Tham số lọc | `<X>Param`, đặt ở `app/dtos/filter` | `ReportFilterParam` |
| Payload ra | `<X>Response`, đặt ở `app/response` | `PayslipResponse` |
| Phân trang | `ResponsePage<T, S>` — thân `data` + `metaData` | — |
| Enum | `UPPER_SNAKE`, khớp giá trị CHECK trong DB | `MISSING_PUNCH` |
| Hằng lỗi | `ErrorMessageOm.<TÊN>` (thông điệp + `HttpStatus`) | `LEAVE_BALANCE_EXCEEDED` |
| Endpoint | `kebab-case`, **danh từ số ít** | `/api/v1/employee`, `/api/v1/report` |
| Hành động không-CRUD | tiền tố gạch dưới `_` | `POST /api/v1/timesheet/_recalculate` |
| Job theo lịch | `<Phạm vi>Scheduler` ở `app/schedulers`, tên khoá là hằng `JOB_*` | `ReportScheduler`, `JOB_MONTHLY_REPORT` |
| Mã đơn | `<prefix><yyMM>-<seq4>` | `NP2608-0142`, `TC2608-0031` |

Comment và message lỗi hướng người dùng viết **tiếng Việt có dấu**;
tên biến, tên bảng, log kỹ thuật viết **tiếng Anh không dấu**.

### 9.2 Tầng và transaction

- `@Transactional` **chỉ** đặt ở tầng service (`domain/services/impl`). Không đặt ở Controller hay Repository.
- Đọc thuần: `@Transactional(readOnly = true)`.
- Controller không chứa logic nghiệp vụ, chỉ validate DTO và uỷ quyền.
- Entity **không** rò rỉ ra ngoài Controller — chuyển sang `*Response` bằng **hàm ánh xạ tường minh**
  (static factory, hoặc lambda truyền vào `ResponsePage`). Cố ý không dùng ánh xạ ngầm theo tên
  trường: entity có quan hệ lazy và có số liệu tiền lương, map nhầm một trường là sai tiền mà
  không ai thấy.
- `open-in-view: false`; nạp quan hệ bằng `JOIN FETCH` hoặc `@EntityGraph`, cấm N+1.
- **Bẫy self-invocation.** Gọi một phương thức `@Transactional` bằng `this.foo()` ngay trong cùng
  lớp thì proxy Spring bị bỏ qua và **không transaction nào được mở** — code chạy, không báo lỗi,
  chỉ là mất tính nguyên tử. Vòng lặp cần mỗi vòng một transaction riêng phải dùng
  `TransactionTemplate` đặt `PROPAGATION_REQUIRES_NEW` (xem `BulkAttendanceCalculationServiceImpl`).
- Ghi hàng loạt (hàng trăm nghìn dòng) đi bằng `JdbcTemplate.batchUpdate`, không đi qua JPA.
  Khi gọi `jdbcTemplate.query(sql, handler, args)` **bắt buộc ép kiểu** `(RowCallbackHandler)`;
  không ép thì trình biên dịch báo *reference to query is ambiguous* — Java chọn overload cho
  lambda ngầm chỉ dựa vào **số tham số**, nên cả lambda dạng khối cũng nhập nhằng.
- Lọc động (tham số có thể null, nhất là enum) viết bằng **JPA Specification**. Không viết
  `@Query` kiểu `(:param IS NULL OR e.x = :param)`: Hibernate 6 không suy được kiểu của tham số
  enum và câu truy vấn nổ **lúc chạy**, không phải lúc biên dịch.

### 9.3 Xử lý lỗi

```java
throw new ExceptionOm(ErrorMessageOm.LEAVE_BALANCE_EXCEEDED,
        "Số ngày phép còn lại (%.1f) không đủ cho đơn %.1f ngày"
            .formatted(remaining, requested));
```

`GlobalExceptionHandler` trả Problem Detail:
```json
{ "type":"/errors/leave-balance-exceeded", "title":"Không đủ ngày phép",
  "status":409, "errorCode":"LEAVE_BALANCE_EXCEEDED",
  "detail":"Số ngày phép còn lại (1.5) không đủ cho đơn 3.0 ngày",
  "instance":"/api/v1/leave-request/88/_submit" }
```

Mapping: `400` dữ liệu sai · `401` chưa đăng nhập · `403` không đủ quyền/ngoài data scope ·
`404` không tồn tại · `409` vi phạm luật nghiệp vụ · `422` validate thất bại · `500` lỗi hệ thống.

### 9.4 Migration

- Mọi thay đổi schema đi qua Flyway: `V<n>__mo_ta_ngan.sql`. Bản mới nhất là **V7**; file kế tiếp
  phải là `V8__`.
- **File migration đã chạy là bất khả xâm phạm.** Flyway lưu checksum CRC32 nội dung file trong
  `flyway_schema_history`. Sửa một ký tự — kể cả comment, kể cả khoảng trắng cuối dòng — làm ứng
  dụng **không khởi động được** với `Validate failed: Migration checksum mismatch`. Muốn thay đổi
  thì viết file `V<n+1>__` mới. `V7__drop_dead_simulation_config.sql` tồn tại đúng vì lý do này.
- `spring.jpa.hibernate.ddl-auto: validate` — **không bao giờ** `update` hay `create`.
- Đổi tên/xoá cột: tách 2 lần phát hành (thêm cột mới → chuyển dữ liệu → xoá cột cũ).
- Cột `jsonb` phải ánh xạ bằng `@JdbcTypeCode(SqlTypes.JSON)`. Để `String` trần thì Hibernate gửi
  `varchar`, PostgreSQL từ chối, và lỗi rơi **trước khi** thân phương thức chạy.

---

## 10. Bộ ca kiểm thử bắt buộc

Engine tính công phải có test cho toàn bộ các tình huống dưới đây
(`DailyCalculatorTest`, dùng Testcontainers PostgreSQL cho test tích hợp).

| # | Tình huống | Kỳ vọng |
|---|---|---|
| 1 | Vào 07:55, ra 17:05, ca HC 08:00–17:00 | `work_minutes = 480`, `NORMAL` |
| 2 | Vào 08:03, grace 5' | `late_minutes = 0`, `NORMAL`, `work_minutes = 477` |
| 3 | Vào 08:12, grace 5' | `late_minutes = 7`, `LATE` |
| 4 | Chỉ có punch vào | `MISSING_PUNCH`, `work_minutes = 0` |
| 5 | Không có punch, ngày làm việc | `ABSENT` |
| 6 | Không punch, có đơn nghỉ APPROVED | `ON_LEAVE`, `leave_day_value = 1.0` |
| 7 | Ca đêm 22:00–06:00, vào 21:50 ngày 10, ra 06:05 ngày 11 | cả hai punch thuộc `work_date = 10`, `night_minutes = 480` |
| 8 | Ca đêm + OT đến 08:00 hôm sau | `ot_weekday = 120`, `ot_night = 0` (06:00–08:00 là ban ngày) |
| 9 | Làm chủ nhật (`WEEKLY_REST`) 8h, có đơn OT duyệt | `ot_weekly_rest_minutes = 480` |
| 10 | Làm ngày 30/04 (`HOLIDAY`) 8h | `ot_holiday_minutes = 480` |
| 11 | Làm ngày thường tới 20:00, **không** có đơn OT, `ot_require_request = true` | `ot = 0`, có note |
| 12 | Đơn OT duyệt 120', thực tế làm 180' | `ot = 120` |
| 13 | 4 punch: 08:00, 12:00, 13:00, 17:00 — `FIRST_LAST` | `work_minutes = 480` (trừ break 60') |
| 14 | 2 punch cách nhau 30 giây | punch thứ 2 bị bỏ, không lỗi |
| 15 | Nghỉ nửa ngày sáng + làm chiều | `work_day_value = 0.5`, `leave_day_value = 0.5` |
| 16 | Đơn giải trình quên chấm ra được duyệt | dùng giờ đề xuất, `status` chuyển từ `MISSING_PUNCH` → `NORMAL` |
| 17 | Punch GPS cách chi nhánh 500m, geofence 200m | `is_valid = false`, không vào tính công |
| 18 | Tính lại ngày đã `is_locked = true` | ném `ExceptionOm(PERIOD_LOCKED)` |
| 19 | Gọi `calculate()` 3 lần liên tiếp | kết quả giống hệt nhau (idempotent) |
| 20 | 2 request duyệt cùng 1 đơn đồng thời | đúng 1 thành công, 1 nhận `OptimisticLockException` |
| 21 | Thu nhập tính thuế 45.000.000 đ, biểu 2026 | thuế = 5.500.000 đ |
| 22 | Thu nhập tính thuế ≤ 0 | thuế = 0, không âm |
| 23 | Lương đóng BH 60.000.000 đ | căn cứ BHXH bị chặn ở 46.800.000 đ |
| 24 | Nhân viên vào làm 01/07 | phép năm = 6 ngày (prorate) |

---

## 11. Việc thường làm

```bash
# Chạy app (Flyway tự chạy V1 → V7 lúc khởi động)
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# Test
./mvnw test                                   # unit
./mvnw verify -Pintegration                   # tích hợp (Testcontainers)

# Tạo migration mới — KHÔNG sửa V1..V7, chỉ thêm file mới
# → services/chamcong/migrations/V8__them_bang_x.sql

# Lấy token
TOKEN=$(curl -s -X POST localhost:8080/api/v1/auth/login \
        -H 'Content-Type: application/json' \
        -d '{"username":"admin","password":"Admin@123"}' | jq -r .accessToken)

# Tính lại công thủ công (chú ý tiền tố _ của hành động không-CRUD)
curl -X POST localhost:8080/api/v1/timesheet/_recalculate \
     -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
     -d '{"employeeIds":[101],"from":"2026-08-01","to":"2026-08-19"}'

# Sinh dữ liệu chấm công mô phỏng (chỉ profile dev, phải bật app.simulation.enabled)
curl -X POST localhost:8080/api/v1/simulation/_run \
     -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
     -d '{"from":"2026-08-01","to":"2026-08-24"}'

# Chạy trọn chuỗi một tháng: tính công → tổng hợp → chốt kỳ → tính lương → dựng báo cáo
curl -X POST localhost:8080/api/v1/job/_run-month-pipeline \
     -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
     -d '{"year":2026,"month":8}'

# Xem nhật ký job
curl -s "localhost:8080/api/v1/job?status=FAILED" -H "Authorization: Bearer $TOKEN"
```

---

## 12. Việc TUYỆT ĐỐI không làm

- Không `UPDATE`/`DELETE` trên `att.raw_punch`.
- Không sửa `attendance_daily` bằng SQL tay — luôn qua `DailyCalculationService`.
- Không hardcode 8 giờ, 26 ngày, 15,5 triệu, 10,5%… trong code Java.
- Không dùng `double` cho tiền, không dùng `float` cho giờ công.
- Không bỏ qua `DataScopeAspect` bằng native query.
- Không đặt `ddl-auto: update`.
- Không tính lương khi kỳ công chưa `LOCKED`.
- Không sửa dòng cấu hình pháp lý cũ — chỉ thêm dòng mới với `effective_from` mới.
- Không log dữ liệu nhạy cảm (lương, CCCD, toạ độ GPS) ở mức INFO.
- Không tự sinh punch thay nhân viên (trừ `source = 'ADMIN'` có audit và lý do).
- **Không sửa file migration đã chạy** — checksum lệch làm app chết lúc khởi động (mục 9.4).
- **Không bật runner mô phỏng ngoài môi trường dev.** `app.simulation.enabled` mặc định `false`;
  bật ở môi trường thật là tự tay đổ dữ liệu chấm công giả vào bảng lương.
- Không gọi phương thức `@Transactional` bằng `this.` trong cùng lớp (mục 9.2).
- Không viết `@Query` lọc động kiểu `(:param IS NULL OR ...)` với tham số enum — dùng Specification.
- Không bỏ `@SchedulerLock` khi thêm job mới: chạy nhiều instance thì job chạy song song và
  báo cáo bị cộng trùng.
- Không để job ghi báo cáo bằng `INSERT` trần — luôn `ON CONFLICT ... DO UPDATE` để chạy lại
  cho ra cùng một kết quả.

---

## 13. Job theo lịch, runner sinh dữ liệu và báo cáo

Chi tiết đầy đủ ở `docs/03-jobs-and-reports.md`. Mục này giữ phần luật buộc phải nhớ khi sửa code.

### 13.1 Nguyên tắc

1. **Mọi job đều idempotent.** Chạy lại một job trên cùng một kỳ phải cho đúng kết quả cũ.
   Bảng báo cáo ghi bằng `ON CONFLICT (company_id, scope_type, scope_id, period_type, period_key)
   DO UPDATE`, không bao giờ `INSERT` trần rồi tính cộng dồn.
2. **Mọi job đều có khoá phân tán.** `@SchedulerLock` (ShedLock, bảng `sys.shedlock`, dùng
   `usingDbTime()`). Thiếu khoá thì hai instance chạy song song và số liệu bị cộng trùng.
3. **Mọi job đều ghi nhật ký.** `JobExecutionService.run(...)` bọc thân job, ghi
   `sys.job_execution` với `job_params` (jsonb), trạng thái `RUNNING/SUCCESS/FAILED` và thông điệp
   lỗi. Job nào không đi qua đây coi như không tồn tại khi đi tìm nguyên nhân sự cố.
4. **`scope_id = 0` nghĩa là phạm vi toàn công ty.** Không dùng `NULL` — `NULL` làm ràng buộc
   `UNIQUE` mất tác dụng và `ON CONFLICT` không bắt được dòng cũ.
5. **Job báo cáo không tự tính lại công.** Nó chỉ đọc số đã chốt. Muốn số mới thì chạy lại chuỗi
   từ bước tính công.

### 13.2 Lịch chạy

Múi giờ mọi cron là `Asia/Ho_Chi_Minh`. Cron đều đọc từ `app.scheduler.*` nên đổi được bằng
biến môi trường, không phải sửa code.

| Job | Cron mặc định | Việc làm |
|---|---|---|
| `DailyCalcJob` | `0 30 0 * * *` | tính lại công `recalc-days-back` ngày gần nhất (mặc định 7) |
| `RealtimeCalcJob` | `0 */15 * * * *` | tính công trong ngày hiện tại |
| `SimulationDailyJob` | `0 5 0 * * *` | sinh chấm công giả cho hôm qua — **chỉ chạy khi `app.simulation.enabled = true`** |
| `MonthlyClosingJob` | `0 0 2 1 * *` | tháng trước: tính lại công → tổng hợp → chốt kỳ → tính lương |
| `MonthlyReportJob` | `0 30 2 1 * *` | dựng báo cáo tháng trước ở cả ba cấp |
| `YearlyReportJob` | `0 0 3 1 1 *` | dựng báo cáo cả năm trước |
| `PartitionMaintenanceJob` | `0 0 2 1 * *` | tạo sẵn partition `att.raw_punch` cho ba tháng tới |
| `StaleJobCleanupJob` | `0 15 * * * *` | đánh dấu `FAILED` cho bản ghi `RUNNING` treo quá lâu |

`MonthlyClosingJob` chạy **trước** `MonthlyReportJob` 30 phút, và đây là ràng buộc thật:
đảo thứ tự thì báo cáo lương dựng trên kỳ chưa chốt.

### 13.3 Ba cấp phạm vi báo cáo

`att.report_attendance` và `pay.report_payroll` cùng dùng khoá
`(company_id, scope_type, scope_id, period_type, period_key)`:

- `scope_type = EMPLOYEE` → `scope_id` là `employee_id`
- `scope_type = DEPARTMENT` → `scope_id` là `department_id`
- `scope_type = COMPANY` → `scope_id = 0`
- `period_type = MONTH` → `period_key` dạng `2026-08`; `period_type = YEAR` → `2026`

Gộp lên cấp phòng ban phải dùng **`LEFT JOIN org.department` + `COALESCE(department_id, 0)`**.
Dùng `INNER JOIN` thì nhân viên chưa gán phòng ban biến mất khỏi tổng công ty và số liệu hụt
mà không có cảnh báo nào.

### 13.4 Runner sinh dữ liệu (`SimulationService`)

Chỉ dành cho môi trường thử nghiệm: sinh nhân viên, roster, punch vào/ra, và đơn nghỉ phép
`ANNUAL` đã duyệt, theo các xác suất trong `app.simulation.*`.

- Cờ chặn: `app.simulation.enabled`, **mặc định `false`**. Tắt thì mọi lời gọi bị từ chối 403.
- Sinh ngẫu nhiên phải **trộn hạt** (murmur3 finalizer) trước khi đưa vào `Random`.
  `new Random(seed + employeeId)` cho các hạt gần nhau, mà `java.util.Random` là LCG:
  hạt tuyến tính gần nhau sinh ra lần rút đầu tiên tương quan với nhau, tức là toàn bộ tỷ lệ
  đi muộn/vắng lệch hẳn khỏi tham số cấu hình.
- Ghi punch và đơn nghỉ bằng CTE `WITH r AS (INSERT ... RETURNING id) INSERT ... SELECT FROM r`
  để đơn nghỉ và các ngày của đơn luôn đi cùng nhau trong một câu lệnh.
- `loadShifts()` bắt buộc phải thấy đủ mã ca `HC, CA1, CA2, CA3`. Thiếu thì ném lỗi ngay,
  **không** trả `null` — trả `null` làm hàng chục nghìn ngày bị ghi nhầm thành `ABSENT`.

### 13.5 API vận hành

| Endpoint | Việc |
|---|---|
| `GET /api/v1/job` | nhật ký job, lọc theo `jobName`, `status`, khoảng thời gian |
| `POST /api/v1/job/_run-month-pipeline` | chạy trọn chuỗi một tháng |
| `POST /api/v1/job/_recalculate-attendance` · `_build-timesheet-summary` · `_lock-timesheet-period` · `_calculate-payroll` · `_build-report` | chạy tay từng bước |
| `GET /api/v1/report/attendance/company/{periodKey}` · `/payroll/company/{periodKey}` · `/attendance/department/{periodKey}` · `/attendance/late-ranking/{periodKey}` | tra cứu số đã dựng |
| `POST /api/v1/simulation/_seed-employees` · `_run` · `_run-year` | sinh dữ liệu thử |

Các endpoint tra cứu **chỉ đọc bảng báo cáo**, không tính lại. Số ra rỗng nghĩa là job dựng
báo cáo chưa chạy cho kỳ đó, không phải kỳ đó không có dữ liệu.
