# Sơ đồ luồng nghiệp vụ — Phần mềm chấm công

Xem bản render trực quan tại `docs/workflows.html`.

---

## 0. Bản đồ tổng thể

```mermaid
flowchart LR
    subgraph N["NGUỒN DỮ LIỆU"]
        D1["Máy vân tay / khuôn mặt"]
        D2["App mobile GPS + selfie"]
        D3["Excel import"]
    end

    subgraph I["INGEST"]
        RP[("att.raw_punch<br/>APPEND ONLY<br/>partition theo tháng")]
    end

    subgraph C["THAM CHIẾU"]
        R[("att.roster<br/>phân ca")]
        H[("att.holiday")]
        RQ[("Đơn từ đã duyệt<br/>leave / OT / adjustment")]
    end

    subgraph T["TÍNH CÔNG"]
        AD[("att.attendance_daily<br/>công theo ngày")]
        TS[("att.timesheet_summary<br/>bảng công tháng")]
    end

    subgraph P["LƯƠNG"]
        PS[("pay.payslip")]
    end

    D1 --> RP
    D2 --> RP
    D3 --> RP
    RP --> AD
    R --> AD
    H --> AD
    RQ --> AD
    AD -->|"chốt kỳ"| TS
    TS -->|"kỳ công LOCKED"| PS
```

**Nguyên tắc một chiều**: dữ liệu chỉ chảy từ trái sang phải.
Sửa dữ liệu thô → tính lại công ngày → tổng hợp lại kỳ → tính lại lương.
Không bao giờ sửa ngược `attendance_daily` mà không có `adjustment_request` được duyệt.

---

## 1. Luồng thu thập dữ liệu chấm công (ingest)

```mermaid
flowchart TD
    A1["Máy chấm công<br/>DeviceSyncJob mỗi 5 phút"] --> B
    A2["App mobile<br/>POST /attendance/checkin"] --> B
    A3["Excel<br/>POST /attendance/import"] --> B
    B["PunchIngestService.ingest()"]

    B --> C{"Tìm được employee_id?"}
    C -->|"Không:<br/>enroll_no lạ"| C1["Ghi is_valid=false<br/>reason=UNKNOWN_ENROLL<br/>cảnh báo HR"]
    C -->|"Có"| D{"Nguồn = MOBILE?"}

    D -->|"Có"| E{"Kiểm tra vị trí"}
    E -->|"mock location"| E1["is_valid=false<br/>MOCK_LOCATION"]
    E -->|"ngoài geofence"| E2["is_valid=false<br/>OUT_OF_GEOFENCE<br/>→ NV phải tạo đơn giải trình"]
    E -->|"accuracy > 100m"| E3["is_valid=false<br/>LOW_ACCURACY"]
    E -->|"Hợp lệ"| F

    D -->|"Không"| F{"punch_time hợp lệ?<br/>không ở tương lai,<br/>không quá 90 ngày"}
    F -->|"Không"| F1["is_valid=false<br/>FUTURE_TIME / TOO_OLD"]
    F -->|"Có"| G

    G["Suy ra work_date<br/>(xét ca đêm)"] --> H["Tính dedupe_hash =<br/>SHA256(emp|device|epoch_s|source)"]
    H --> I["INSERT ... ON CONFLICT DO NOTHING"]
    I --> J{"Đã tồn tại?"}
    J -->|"Có"| J1["Bỏ qua, đếm duplicate"]
    J -->|"Không"| K["Ghi thành công<br/>trả HTTP 202"]
    K --> L["Đẩy sự kiện PunchRecorded<br/>vào sys.outbox_event"]
    L --> M["RealtimeCalcJob (15 phút)<br/>tính lại công ngày đó"]

    C1 --> N["Dashboard dữ liệu bất thường<br/>HR xử lý thủ công"]
    E1 --> N
    E2 --> N
    E3 --> N
    F1 --> N
```

**Luật quan trọng**: `raw_punch` **không bao giờ** bị UPDATE hay DELETE. Punch sai được đánh dấu
`is_valid = false`; punch thiếu được bù bằng `adjustment_request` chứ không chèn thêm punch giả
(trừ khi admin dùng `source = 'ADMIN'` và bị ghi audit).

---

## 2. Luồng tính công một ngày (trái tim hệ thống)

```mermaid
flowchart TD
    S["calculate(employeeId, workDate)"] --> L0{"attendance_daily<br/>đã is_locked?"}
    L0 -->|"Có"| LX["DỪNG - không tính lại<br/>ném ExceptionOm"]
    L0 -->|"Không"| A

    A["Lấy roster(employeeId, workDate)"] --> B{"Loại ngày?"}
    B -->|"Không có roster"| B0["Sinh từ employee_schedule<br/>nếu vẫn không có → DAY_OFF"]
    B -->|"is_day_off"| C1["day_type = DAY_OFF<br/>hoặc WEEKLY_REST"]
    B -->|"Trùng att.holiday"| C2["day_type = HOLIDAY"]
    B -->|"Có ca"| C3["day_type = WORKING<br/>expected_in/out từ shift"]

    C1 --> D
    C2 --> D
    C3 --> D
    B0 --> D

    D["Lấy raw_punch is_valid=true<br/>trong cửa sổ ca<br/>(check_in_window_before → check_out_window_after)"]
    D --> E["Loại punch trùng trong<br/>duplicate_window_seconds"]
    E --> F["Ghép cặp theo pair_strategy<br/>FIRST_LAST: sớm nhất = IN, muộn nhất = OUT"]
    F --> G{"Có đơn adjustment<br/>APPROVED cho ngày này?"}
    G -->|"Có"| G1["Ghi đè giờ vào/ra<br/>bằng giá trị được duyệt<br/>lưu applied_adjustment_id"]
    G -->|"Không"| H
    G1 --> H

    H{"Đủ cặp vào-ra?"}
    H -->|"Thiếu 1 hoặc cả 2"| H1{"missing_punch_policy"}
    H1 -->|"FLAG"| H2["status = MISSING_PUNCH<br/>work_minutes = 0<br/>has_violation = true<br/>chờ giải trình"]
    H1 -->|"ABSENT"| H3["status = ABSENT"]
    H -->|"Đủ"| I

    I["work_minutes = phần giao của<br/>[in, out] với [expected_in, expected_out]<br/>trừ break không hưởng lương"]
    I --> J["late_minutes = max(0, in - expected_in - late_grace)"]
    J --> K["early_leave_minutes = max(0, expected_out - out - early_grace)"]
    K --> M["night_minutes = phần giao của<br/>[in,out] với 22:00-06:00"]

    M --> N{"day_type?"}
    N -->|"WORKING"| N1["OT = phần vượt ngoài ca<br/>→ ot_weekday_minutes"]
    N -->|"WEEKLY_REST"| N2["Toàn bộ giờ làm<br/>→ ot_weekly_rest_minutes"]
    N -->|"HOLIDAY"| N3["Toàn bộ giờ làm<br/>→ ot_holiday_minutes"]

    N1 --> O
    N2 --> O
    N3 --> O
    O{"shift.ot_require_request?"}
    O -->|"Có"| O1["Cắt OT theo<br/>overtime_request APPROVED<br/>ot = min(thực tế, được duyệt)"]
    O -->|"Không"| O2["Giữ nguyên OT thực tế"]
    O1 --> P
    O2 --> P

    P["ot_night_minutes = phần OT<br/>rơi vào 22:00-06:00"]
    P --> Q{"Có leave_request_day<br/>APPROVED?"}
    Q -->|"Có"| Q1["leave_minutes, leave_day_value<br/>status = ON_LEAVE (nếu nghỉ cả ngày)<br/>lưu applied_leave_id"]
    Q -->|"Không"| R
    Q1 --> R

    R["Quy đổi work_day_value:<br/>≥ min_minutes_full_day → 1.0<br/>≥ min_minutes_half_day → 0.5<br/>còn lại → 0.0"]
    R --> T["Xác định status cuối:<br/>NORMAL / LATE / EARLY_LEAVE /<br/>LATE_AND_EARLY / ABSENT / ON_LEAVE"]
    T --> U["UPSERT attendance_daily<br/>+ ghi attendance_daily_punch (truy vết)"]
    U --> V["calc_version++, calculated_at = now()"]
```

---

## 3. Luồng đơn từ và duyệt

```mermaid
stateDiagram-v2
    [*] --> DRAFT: Nhân viên tạo đơn
    DRAFT --> DRAFT: Sửa nội dung
    DRAFT --> [*]: Xoá
    DRAFT --> PENDING: submit()<br/>(validate + giữ chỗ quỹ phép)

    PENDING --> PENDING: Duyệt bước i, còn bước i+1
    PENDING --> APPROVED: Duyệt bước cuối
    PENDING --> REJECTED: Bất kỳ người duyệt từ chối
    PENDING --> RECALLED: NV thu hồi khi chưa ai duyệt

    APPROVED --> CANCELLED: Huỷ có lý do<br/>(chỉ khi kỳ công chưa LOCKED)

    REJECTED --> [*]: Trả pending_days
    RECALLED --> [*]: Trả pending_days
    CANCELLED --> [*]: Trả used_days
    APPROVED --> [*]: pending_days → used_days
```

```mermaid
sequenceDiagram
    autonumber
    actor NV as Nhân viên
    participant API as LeaveController
    participant SV as LeaveRequestService
    participant BL as LeaveBalanceService
    participant AE as ApprovalEngine
    participant DB as PostgreSQL
    actor QL as Quản lý
    participant TS as Timesheet

    NV->>API: POST /leave-requests (loại, từ, đến, lý do)
    API->>SV: create()
    SV->>SV: Bung ra từng ngày,<br/>loại ngày lễ + ngày nghỉ tuần
    SV->>SV: Kiểm tra chồng lấn đơn khác
    SV->>BL: checkBalance(NV, loại, số ngày)
    BL-->>SV: OK / LEAVE_BALANCE_EXCEEDED
    SV->>DB: INSERT leave_request (DRAFT) + leave_request_day
    SV-->>NV: 201 requestNo = NP2608-0142

    NV->>API: POST /leave-requests/{id}/submit
    API->>SV: submit()
    SV->>BL: hold(pending_days += n) — optimistic lock
    SV->>AE: startFlow(LEAVE, id)
    AE->>DB: Chọn approval_flow theo condition_expr<br/>(priority nhỏ nhất khớp)
    AE->>AE: Resolve người duyệt từng bước<br/>(DIRECT_MANAGER / HR / ROLE)
    AE->>DB: INSERT approval_task bước 1 (PENDING)
    AE->>DB: INSERT sys.outbox_event (ApprovalRequested)
    SV-->>NV: 200 status = PENDING

    Note over AE,QL: OutboxRelayJob gửi thông báo
    AE-->>QL: Push + email "Có đơn cần duyệt"

    QL->>API: POST /approvals/{taskId}/approve
    API->>AE: approve(taskId, comment)
    AE->>DB: UPDATE approval_task → APPROVED
    AE->>AE: Còn bước sau?
    alt Còn bước
        AE->>DB: Tạo approval_task bước kế tiếp
        AE-->>QL: Thông báo người duyệt tiếp theo
    else Bước cuối
        AE->>SV: onApproved(LEAVE, id)
        SV->>BL: commit(pending_days -= n, used_days += n)
        SV->>DB: UPDATE leave_request → APPROVED
        SV->>TS: Tính lại công các ngày trong đơn
        SV-->>NV: Thông báo "Đơn đã được duyệt"
    end
```

**Quy tắc chọn người duyệt (`ApproverResolver`)**

| approver_type | Cách xác định |
|---|---|
| `DIRECT_MANAGER` | `employee.direct_manager_id` → user tương ứng |
| `DEPARTMENT_HEAD` | `department.manager_employee_id` của phòng nhân viên |
| `PARENT_DEPARTMENT_HEAD` | trưởng phòng cấp trên theo `tree_path` |
| `HR` | tất cả user có role `ROLE_HR` (bất kỳ ai duyệt là xong) |
| `ROLE` | tất cả user có role `approver_ref` |
| `SPECIFIC_USER` | user id = `approver_ref` |
| `AUTO_APPROVE` | tự động duyệt, ghi audit |

Nếu không resolve được người duyệt → leo lên cấp trên kế tiếp; hết cấp → giao cho `ROLE_HR`.
Nếu người duyệt trùng người tạo đơn và `skip_if_self = true` → bỏ qua bước đó.

---

## 4. Luồng chốt kỳ công

```mermaid
flowchart TD
    A["Hết kỳ (ngày cutoff, VD 25 hàng tháng)"] --> B["PeriodCalculationService.calculate(periodId)"]
    B --> C["Kiểm tra tiền điều kiện"]
    C --> C1{"Còn đơn PENDING<br/>trong kỳ?"}
    C1 -->|"Có"| C2["Cảnh báo danh sách<br/>HR nhắc duyệt gấp"]
    C1 -->|"Không"| D
    C2 --> D

    D{"Còn ngày MISSING_PUNCH<br/>chưa giải trình?"}
    D -->|"Có"| D1["Xuất danh sách<br/>gửi NV giải trình<br/>hạn confirm_deadline_days"]
    D -->|"Không"| E
    D1 --> E

    E["period.status = CALCULATING"]
    E --> F["Spring Batch: tính lại attendance_daily<br/>cho toàn bộ NV trong kỳ<br/>(partition theo employee_id % 8)"]
    F --> G["Tổng hợp → timesheet_summary<br/>SUM ngày công, OT, đi muộn, nghỉ..."]
    G --> H["period.status = REVIEW"]

    H --> I["Nhân viên xem & xác nhận<br/>GET /timesheet/summary"]
    I --> J{"Nhân viên phản hồi?"}
    J -->|"Đồng ý"| J1["summary.status = CONFIRMED"]
    J -->|"Khiếu nại"| J2["summary.status = DISPUTED<br/>→ tạo adjustment_request"]
    J -->|"Quá hạn"| J3["Tự động CONFIRMED"]

    J2 --> K["HR/QL xử lý đơn<br/>→ tính lại ngày liên quan<br/>→ tổng hợp lại"]
    K --> I

    J1 --> L
    J3 --> L
    L["Quản lý duyệt bảng công phòng ban"]
    L --> M["HR chốt kỳ: POST /periods/{id}/lock"]
    M --> N["Set is_locked=true cho toàn bộ<br/>attendance_daily trong kỳ<br/>period.status = LOCKED"]
    N --> O["Ghi sys.audit_log (LOCK)<br/>Phát sự kiện TimesheetLocked"]
    O --> P["Sẵn sàng tính lương"]

    N -.->|"Phát hiện sai sót sau khi chốt"| Q["Chỉ ROLE_ADMIN được unlock<br/>bắt buộc nhập lý do<br/>ghi audit đầy đủ"]
    Q --> E
```

---

## 5. Luồng tính lương

```mermaid
flowchart TD
    A["Kỳ công LOCKED"] --> B["Tạo payroll_period<br/>gắn timesheet_period_id"]
    B --> C["POST /payroll/periods/{id}/calculate"]
    C --> D["Với mỗi nhân viên:"]

    D --> E["Lấy hợp đồng ACTIVE tại kỳ<br/>→ base_salary, insurance_salary, salary_rate"]
    E --> F["Lấy timesheet_summary<br/>→ ngày công, OT, nghỉ"]

    F --> G["① Lương theo ngày công<br/>= base_salary × salary_rate<br/>÷ standard_work_days<br/>× (actual + paid_leave)"]
    G --> H["② Đơn giá giờ<br/>= base_salary ÷ standard_work_days ÷ 8"]
    H --> I["③ Tiền OT<br/>= giờ_thường×1.5 + giờ_nghỉtuần×2.0<br/>+ giờ_lễ×3.0 + giờ_đêm×0.3<br/>+ OT_đêm×0.2 — tất cả × đơn giá giờ"]
    I --> J["④ Phụ cấp<br/>từ employee_salary_component<br/>(prorate theo ngày công nếu cấu hình)"]
    J --> K["⑤ GROSS = ① + ③ + ④ + thưởng"]

    K --> L["⑥ Bảo hiểm<br/>căn cứ = min(insurance_salary, trần)<br/>NLĐ 10,5% | Cty 21,5%"]
    L --> M["⑦ Thu nhập chịu thuế<br/>= GROSS − khoản miễn thuế<br/>(OT phần vượt lương thường, ăn ca ≤ trần)"]
    M --> N["⑧ Thu nhập tính thuế<br/>= ⑦ − bảo hiểm NLĐ<br/>− giảm trừ bản thân 15,5tr<br/>− 6,2tr × số người phụ thuộc"]
    N --> O["⑨ Thuế TNCN<br/>biểu luỹ tiến 5 bậc<br/>(dùng số trừ nhanh)"]
    O --> P["⑩ NET = GROSS − bảo hiểm NLĐ<br/>− thuế − công đoàn − tạm ứng<br/>− khấu trừ khác"]

    P --> Q["Ghi payslip + payslip_detail<br/>mỗi khoản 1 dòng kèm calc_note"]
    Q --> R["period.status = CALCULATED"]
    R --> S["Kế toán rà soát,<br/>đối chiếu tổng quỹ lương"]
    S --> T{"Đúng?"}
    T -->|"Không"| U["Sửa dữ liệu nguồn<br/>→ tính lại toàn kỳ"]
    U --> C
    T -->|"Đúng"| V["APPROVED → PUBLISHED<br/>NV xem phiếu lương trên app"]
    V --> W["Xuất file chuyển khoản ngân hàng<br/>+ tờ khai thuế TNCN"]
```

---

## 6. Luồng phân ca

```mermaid
flowchart LR
    A["work_schedule<br/>(mẫu lịch tuần / xoay ca)"] --> B["employee_schedule<br/>(gán mẫu cho NV<br/>từ ngày → đến ngày)"]
    B --> C["RosterGenerateJob<br/>01:00 ngày 25 hàng tháng"]
    C --> D["att.roster<br/>1 dòng / NV / ngày"]

    E["HR đổi ca thủ công<br/>PUT /rosters/{emp}/{date}"] --> D
    F["Đơn đổi ca giữa 2 NV<br/>được duyệt"] --> D
    G["Import Excel lịch"] --> D

    D --> H["DailyCalculator đọc roster<br/>làm căn cứ tính công"]

    style D fill:#fef3c7,stroke:#d97706
```

**Thứ tự ưu tiên khi xác định ca của một ngày**: `roster` (MANUAL/SWAP) → `roster` (SCHEDULE)
→ sinh tại chỗ từ `employee_schedule` → nếu không có gì → `DAY_OFF`.
Không được sửa `roster` của ngày thuộc kỳ công đã `LOCKED`.
