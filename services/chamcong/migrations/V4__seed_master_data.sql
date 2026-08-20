-- =====================================================================
-- V4: DỮ LIỆU DANH MỤC & THAM SỐ PHÁP LÝ
-- LƯU Ý: các con số dưới đây là tham số cấu hình, HR phải rà soát lại
--        mỗi khi có văn bản pháp luật mới. KHÔNG hardcode trong code Java.
-- =====================================================================

-- --- Công ty / chi nhánh mẫu -----------------------------------------
INSERT INTO org.company (id, code, name, short_name, timezone) VALUES
    (1, 'CTY', 'Công ty TNHH Mẫu', 'CTY Mẫu', 'Asia/Ho_Chi_Minh')
ON CONFLICT DO NOTHING;
SELECT setval(pg_get_serial_sequence('org.company','id'), 1, true);

INSERT INTO org.branch (id, company_id, code, name, min_wage_region, latitude, longitude, geofence_radius_m) VALUES
    (1, 1, 'HN', 'Trụ sở Hà Nội',   1, 21.0278000, 105.8342000, 200),
    (2, 1, 'HCM','Chi nhánh TP.HCM', 1, 10.7626000, 106.6602000, 200)
ON CONFLICT DO NOTHING;
SELECT setval(pg_get_serial_sequence('org.branch','id'), 2, true);

-- --- Quyền hệ thống ---------------------------------------------------
INSERT INTO sys.permission (code, name, module) VALUES
    ('employee:view','Xem hồ sơ nhân viên','ORG'),
    ('employee:manage','Quản lý hồ sơ nhân viên','ORG'),
    ('device:manage','Quản lý máy chấm công','ATTENDANCE'),
    ('punch:view','Xem dữ liệu chấm công','ATTENDANCE'),
    ('punch:import','Import dữ liệu chấm công','ATTENDANCE'),
    ('punch:checkin','Chấm công cá nhân','ATTENDANCE'),
    ('roster:manage','Phân ca','ATTENDANCE'),
    ('request:create','Tạo đơn từ','REQUEST'),
    ('request:approve','Duyệt đơn từ','REQUEST'),
    ('timesheet:view','Xem bảng công','TIMESHEET'),
    ('timesheet:calculate','Tính công','TIMESHEET'),
    ('timesheet:lock','Chốt kỳ công','TIMESHEET'),
    ('payroll:view','Xem bảng lương','PAYROLL'),
    ('payroll:calculate','Tính lương','PAYROLL'),
    ('payroll:approve','Duyệt bảng lương','PAYROLL'),
    ('payslip:view_self','Xem phiếu lương cá nhân','PAYROLL'),
    ('config:manage','Quản trị cấu hình','SYSTEM'),
    ('audit:view','Xem nhật ký hệ thống','SYSTEM')
ON CONFLICT (code) DO NOTHING;

INSERT INTO sys.role (code, name, data_scope, is_system) VALUES
    ('ROLE_ADMIN',    'Quản trị hệ thống',   'ALL',             TRUE),
    ('ROLE_HR',       'Nhân sự',             'ALL',             TRUE),
    ('ROLE_PAYROLL',  'Kế toán tiền lương',  'ALL',             TRUE),
    ('ROLE_MANAGER',  'Quản lý bộ phận',     'DEPARTMENT_TREE', TRUE),
    ('ROLE_EMPLOYEE', 'Nhân viên',           'SELF',            TRUE)
ON CONFLICT (code) DO NOTHING;

-- Gán quyền: ADMIN có tất cả
INSERT INTO sys.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys.role r CROSS JOIN sys.permission p
WHERE r.code = 'ROLE_ADMIN'
ON CONFLICT DO NOTHING;

INSERT INTO sys.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys.role r JOIN sys.permission p ON p.code IN
    ('employee:view','employee:manage','device:manage','punch:view','punch:import',
     'roster:manage','request:create','request:approve','timesheet:view',
     'timesheet:calculate','timesheet:lock','audit:view')
WHERE r.code = 'ROLE_HR' ON CONFLICT DO NOTHING;

INSERT INTO sys.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys.role r JOIN sys.permission p ON p.code IN
    ('employee:view','punch:view','request:create','request:approve','timesheet:view')
WHERE r.code = 'ROLE_MANAGER' ON CONFLICT DO NOTHING;

INSERT INTO sys.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys.role r JOIN sys.permission p ON p.code IN
    ('punch:checkin','request:create','timesheet:view','payslip:view_self')
WHERE r.code = 'ROLE_EMPLOYEE' ON CONFLICT DO NOTHING;

-- --- Ca làm việc ------------------------------------------------------
INSERT INTO att.shift (code, name, start_time, end_time, cross_midnight, break_minutes,
                       standard_work_minutes, late_grace_minutes, early_leave_grace_minutes,
                       min_minutes_half_day, min_minutes_full_day, is_night_shift, allow_ot_after) VALUES
    ('HC',   'Hành chính 8h (08:00-17:00)', '08:00', '17:00', FALSE, 60, 480, 5, 5, 180, 420, FALSE, TRUE),
    ('HC7',  'Hành chính 7h30 (08:00-17:30) T2-T6', '08:00', '17:30', FALSE, 90, 480, 5, 5, 180, 420, FALSE, TRUE),
    ('CA1',  'Ca 1 (06:00-14:00)', '06:00', '14:00', FALSE, 30, 450, 0, 0, 180, 420, FALSE, TRUE),
    ('CA2',  'Ca 2 (14:00-22:00)', '14:00', '22:00', FALSE, 30, 450, 0, 0, 180, 420, FALSE, TRUE),
    ('CA3',  'Ca 3 đêm (22:00-06:00)', '22:00', '06:00', TRUE,  30, 450, 0, 0, 180, 420, TRUE,  TRUE),
    ('SANG', 'Nửa ngày sáng (08:00-12:00)', '08:00', '12:00', FALSE, 0, 240, 5, 5, 120, 210, FALSE, FALSE),
    ('CHIEU','Nửa ngày chiều (13:00-17:00)', '13:00', '17:00', FALSE, 0, 240, 5, 5, 120, 210, FALSE, FALSE)
ON CONFLICT (code) DO NOTHING;

INSERT INTO att.shift_break (shift_id, start_time, end_time, is_paid, sort_order)
SELECT id, '12:00', '13:00', FALSE, 1 FROM att.shift WHERE code = 'HC'
ON CONFLICT DO NOTHING;
INSERT INTO att.shift_break (shift_id, start_time, end_time, is_paid, sort_order)
SELECT id, '12:00', '13:30', FALSE, 1 FROM att.shift WHERE code = 'HC7'
ON CONFLICT DO NOTHING;

-- --- Lịch làm việc mẫu: T2-T6 hành chính, T7 & CN nghỉ ----------------
INSERT INTO att.work_schedule (id, code, name, cycle_type, cycle_length, is_default) VALUES
    (1, 'HC5', 'Hành chính T2-T6', 'WEEKLY', 7, TRUE),
    (2, 'HC6', 'Hành chính T2-T7 (nghỉ CN)', 'WEEKLY', 7, FALSE),
    (3, 'XOAY3', 'Xoay 3 ca (chu kỳ 6 ngày)', 'ROTATION', 6, FALSE)
ON CONFLICT DO NOTHING;
SELECT setval(pg_get_serial_sequence('att.work_schedule','id'), 3, true);

INSERT INTO att.work_schedule_detail (schedule_id, day_index, shift_id, is_day_off, is_weekly_rest)
SELECT 1, d, (SELECT id FROM att.shift WHERE code='HC'), FALSE, FALSE FROM generate_series(1,5) d
ON CONFLICT DO NOTHING;
INSERT INTO att.work_schedule_detail (schedule_id, day_index, shift_id, is_day_off, is_weekly_rest) VALUES
    (1, 6, NULL, TRUE, FALSE),   -- Thứ 7 nghỉ
    (1, 7, NULL, TRUE, TRUE)     -- Chủ nhật = ngày nghỉ hằng tuần
ON CONFLICT DO NOTHING;

INSERT INTO att.work_schedule_detail (schedule_id, day_index, shift_id, is_day_off, is_weekly_rest)
SELECT 2, d, (SELECT id FROM att.shift WHERE code='HC'), FALSE, FALSE FROM generate_series(1,6) d
ON CONFLICT DO NOTHING;
INSERT INTO att.work_schedule_detail (schedule_id, day_index, shift_id, is_day_off, is_weekly_rest) VALUES
    (2, 7, NULL, TRUE, TRUE)
ON CONFLICT DO NOTHING;

-- --- Ngày lễ 2026 (BẮT BUỘC rà soát theo thông báo chính thức hằng năm) ---
INSERT INTO att.holiday (company_id, holiday_date, name, holiday_type, ot_rate) VALUES
    (1, '2026-01-01', 'Tết Dương lịch',                    'PUBLIC', 3.00),
    (1, '2026-02-16', 'Tết Nguyên đán Bính Ngọ (29 tháng Chạp)', 'PUBLIC', 3.00),
    (1, '2026-02-17', 'Tết Nguyên đán - Mùng 1',           'PUBLIC', 3.00),
    (1, '2026-02-18', 'Tết Nguyên đán - Mùng 2',           'PUBLIC', 3.00),
    (1, '2026-02-19', 'Tết Nguyên đán - Mùng 3',           'PUBLIC', 3.00),
    (1, '2026-02-20', 'Tết Nguyên đán - Mùng 4',           'PUBLIC', 3.00),
    (1, '2026-04-26', 'Giỗ Tổ Hùng Vương (10/3 ÂL)',       'PUBLIC', 3.00),
    (1, '2026-04-30', 'Ngày Giải phóng miền Nam',          'PUBLIC', 3.00),
    (1, '2026-05-01', 'Ngày Quốc tế Lao động',             'PUBLIC', 3.00),
    (1, '2026-09-01', 'Nghỉ Quốc khánh (ngày liền kề)',    'PUBLIC', 3.00),
    (1, '2026-09-02', 'Quốc khánh',                        'PUBLIC', 3.00)
ON CONFLICT DO NOTHING;

-- --- Loại nghỉ phép ---------------------------------------------------
INSERT INTO att.leave_type (code, name, is_paid, paid_ratio, deduct_annual_quota, count_as_work_day,
                            paid_by_insurance, max_days_per_year, min_advance_days, require_attachment,
                            allow_half_day, gender_restriction, sort_order) VALUES
    ('ANNUAL',    'Nghỉ phép năm',              TRUE, 1.0000, TRUE,  TRUE,  FALSE, NULL, 1, FALSE, TRUE,  NULL, 1),
    ('UNPAID',    'Nghỉ không lương',           FALSE,0.0000, FALSE, FALSE, FALSE, NULL, 1, FALSE, TRUE,  NULL, 2),
    ('SICK',      'Nghỉ ốm (BHXH chi trả)',     TRUE, 0.7500, FALSE, TRUE,  TRUE,  30,   0, TRUE,  TRUE,  NULL, 3),
    ('MATERNITY', 'Nghỉ thai sản',              TRUE, 1.0000, FALSE, TRUE,  TRUE,  180,  15,TRUE,  FALSE, 'FEMALE', 4),
    ('PATERNITY', 'Nghỉ vợ sinh con',           TRUE, 1.0000, FALSE, TRUE,  TRUE,  14,   0, TRUE,  FALSE, 'MALE', 5),
    ('MARRIAGE',  'Nghỉ cưới bản thân',         TRUE, 1.0000, FALSE, TRUE,  FALSE, 3,    7, FALSE, FALSE, NULL, 6),
    ('CHILD_MARRIAGE','Nghỉ cưới con',          TRUE, 1.0000, FALSE, TRUE,  FALSE, 1,    7, FALSE, FALSE, NULL, 7),
    ('BEREAVEMENT','Nghỉ tang (tứ thân phụ mẫu, vợ/chồng, con)', TRUE, 1.0000, FALSE, TRUE, FALSE, 3, 0, FALSE, FALSE, NULL, 8),
    ('COMP_OFF',  'Nghỉ bù tăng ca',            TRUE, 1.0000, FALSE, TRUE,  FALSE, NULL, 1, FALSE, TRUE,  NULL, 9),
    ('SENIORITY', 'Phép thâm niên',             TRUE, 1.0000, TRUE,  TRUE,  FALSE, NULL, 1, FALSE, TRUE,  NULL, 10)
ON CONFLICT (code) DO NOTHING;

-- --- Hệ số lương làm thêm giờ (Điều 98 Bộ luật Lao động 2019) ---------
INSERT INTO att.ot_rate_config (code, name, rate, effective_from, legal_ref) VALUES
    ('OT_WEEKDAY',     'Làm thêm ngày thường',                    1.50, '2021-01-01', 'Điều 98.1.a BLLĐ 2019'),
    ('OT_WEEKLY_REST', 'Làm thêm ngày nghỉ hằng tuần',            2.00, '2021-01-01', 'Điều 98.1.b BLLĐ 2019'),
    ('OT_HOLIDAY',     'Làm thêm ngày lễ, tết, ngày nghỉ có hưởng lương', 3.00, '2021-01-01', 'Điều 98.1.c BLLĐ 2019'),
    ('NIGHT_EXTRA',    'Phụ cấp làm việc ban đêm (22h-06h)',      0.30, '2021-01-01', 'Điều 98.2 BLLĐ 2019'),
    ('OT_NIGHT_EXTRA', 'Làm thêm vào ban đêm - cộng thêm',        0.20, '2021-01-01', 'Điều 98.3 BLLĐ 2019')
ON CONFLICT DO NOTHING;

-- --- Giới hạn giờ làm thêm (Điều 107 BLLĐ 2019, NĐ 145/2020) ----------
INSERT INTO att.ot_quota_config (scope, max_minutes, applies_to, is_hard_limit, effective_from, legal_ref) VALUES
    ('DAY',   240,   'ALL', TRUE,  '2021-01-01', 'Không quá 50% số giờ làm việc bình thường trong 1 ngày'),
    ('WEEK',  720,   'ALL', FALSE, '2021-01-01', 'Tổng giờ làm bình thường + làm thêm không quá 12h/ngày'),
    ('MONTH', 2400,  'ALL', TRUE,  '2021-01-01', 'Không quá 40 giờ/tháng - Điều 107.2.b BLLĐ 2019'),
    ('YEAR',  12000, 'ALL', TRUE,  '2021-01-01', 'Không quá 200 giờ/năm - Điều 107.2.c BLLĐ 2019')
ON CONFLICT DO NOTHING;

-- --- Lương tối thiểu vùng (Nghị định 293/2025/NĐ-CP, từ 01/01/2026) ---
INSERT INTO pay.min_wage_region (region, monthly_amount, hourly_amount, effective_from, legal_ref) VALUES
    (1, 5310000, 25500, '2026-01-01', 'Nghị định 293/2025/NĐ-CP'),
    (2, 4730000, 22700, '2026-01-01', 'Nghị định 293/2025/NĐ-CP'),
    (3, 4140000, 20000, '2026-01-01', 'Nghị định 293/2025/NĐ-CP'),
    (4, 3700000, 17800, '2026-01-01', 'Nghị định 293/2025/NĐ-CP')
ON CONFLICT DO NOTHING;

-- --- Tỷ lệ đóng bảo hiểm bắt buộc (áp dụng 2026) ----------------------
-- NLĐ 10,5% | NSDLĐ 21,5% | Trần BHXH-BHYT = 20 x mức tham chiếu; trần BHTN = 20 x LTT vùng
INSERT INTO pay.insurance_policy (code, name, employee_rate, employer_rate, ceiling_base, ceiling_multiplier, effective_from, legal_ref) VALUES
    ('BHXH',  'Bảo hiểm xã hội (hưu trí, tử tuất, ốm đau, thai sản)', 0.080000, 0.170000, 'REFERENCE',       20, '2026-01-01', 'Luật BHXH 2024'),
    ('BHTNLD','Bảo hiểm tai nạn lao động - bệnh nghề nghiệp',          0.000000, 0.005000, 'REFERENCE',       20, '2026-01-01', 'Nghị định 58/2020/NĐ-CP'),
    ('BHYT',  'Bảo hiểm y tế',                                         0.015000, 0.030000, 'REFERENCE',       20, '2026-01-01', 'Luật BHYT'),
    ('BHTN',  'Bảo hiểm thất nghiệp',                                  0.010000, 0.010000, 'MIN_WAGE_REGION', 20, '2026-01-01', 'Luật Việc làm')
ON CONFLICT DO NOTHING;

-- --- Giảm trừ gia cảnh (Nghị quyết 110/2025/UBTVQH15, từ kỳ tính thuế 2026) ---
INSERT INTO pay.tax_setting (personal_deduction, dependent_deduction, effective_from, legal_ref) VALUES
    (11000000, 4400000, '2020-07-01', 'Nghị quyết 954/2020/UBTVQH14'),
    (15500000, 6200000, '2026-01-01', 'Nghị quyết 110/2025/UBTVQH15')
ON CONFLICT DO NOTHING;

-- --- Biểu thuế TNCN luỹ tiến ------------------------------------------
-- Biểu 7 bậc (đến hết kỳ tính thuế 2025)
INSERT INTO pay.tax_bracket (bracket_order, from_amount, to_amount, rate, quick_deduction, effective_from, legal_ref) VALUES
    (1, 0,         5000000,   0.0500, 0,         '2009-01-01', 'Luật Thuế TNCN 2007'),
    (2, 5000000,   10000000,  0.1000, 250000,    '2009-01-01', 'Luật Thuế TNCN 2007'),
    (3, 10000000,  18000000,  0.1500, 750000,    '2009-01-01', 'Luật Thuế TNCN 2007'),
    (4, 18000000,  32000000,  0.2000, 1650000,   '2009-01-01', 'Luật Thuế TNCN 2007'),
    (5, 32000000,  52000000,  0.2500, 3250000,   '2009-01-01', 'Luật Thuế TNCN 2007'),
    (6, 52000000,  80000000,  0.3000, 5850000,   '2009-01-01', 'Luật Thuế TNCN 2007'),
    (7, 80000000,  NULL,      0.3500, 9850000,   '2009-01-01', 'Luật Thuế TNCN 2007')
ON CONFLICT DO NOTHING;

-- Biểu 5 bậc (Luật Thuế TNCN 2025, áp dụng từ kỳ tính thuế 2026)
INSERT INTO pay.tax_bracket (bracket_order, from_amount, to_amount, rate, quick_deduction, effective_from, legal_ref) VALUES
    (1, 0,          10000000,  0.0500, 0,         '2026-01-01', 'Điều 9 Luật Thuế TNCN 2025'),
    (2, 10000000,   30000000,  0.1000, 500000,    '2026-01-01', 'Điều 9 Luật Thuế TNCN 2025'),
    (3, 30000000,   60000000,  0.2000, 3500000,   '2026-01-01', 'Điều 9 Luật Thuế TNCN 2025'),
    (4, 60000000,   100000000, 0.3000, 9500000,   '2026-01-01', 'Điều 9 Luật Thuế TNCN 2025'),
    (5, 100000000,  NULL,      0.3500, 14500000,  '2026-01-01', 'Điều 9 Luật Thuế TNCN 2025')
ON CONFLICT DO NOTHING;

UPDATE pay.tax_bracket SET effective_to = '2025-12-31' WHERE effective_from = '2009-01-01';
UPDATE pay.tax_setting SET effective_to = '2025-12-31' WHERE effective_from = '2020-07-01';

-- --- Khoản lương mẫu --------------------------------------------------
INSERT INTO pay.salary_component (code, name, component_type, calc_type, is_taxable, is_insurance_base,
                                  prorate_by_workday, tax_free_limit, display_order, is_system) VALUES
    ('BASIC',      'Lương cơ bản theo ngày công', 'EARNING',   'SYSTEM',       TRUE,  TRUE,  TRUE,  NULL,    10, TRUE),
    ('OT',         'Tiền làm thêm giờ',           'EARNING',   'SYSTEM',       FALSE, FALSE, FALSE, NULL,    20, TRUE),
    ('ALLOW_LUNCH','Phụ cấp ăn ca',               'EARNING',   'FIXED',        TRUE,  FALSE, TRUE,  730000,  30, FALSE),
    ('ALLOW_FUEL', 'Phụ cấp xăng xe',             'EARNING',   'FIXED',        TRUE,  FALSE, TRUE,  NULL,    31, FALSE),
    ('ALLOW_PHONE','Phụ cấp điện thoại',          'EARNING',   'FIXED',        FALSE, FALSE, TRUE,  NULL,    32, FALSE),
    ('ALLOW_POS',  'Phụ cấp chức vụ',             'EARNING',   'FIXED',        TRUE,  TRUE,  TRUE,  NULL,    33, FALSE),
    ('ALLOW_ATT',  'Phụ cấp chuyên cần',          'EARNING',   'FIXED',        TRUE,  FALSE, FALSE, NULL,    34, FALSE),
    ('BONUS',      'Thưởng',                      'EARNING',   'FIXED',        TRUE,  FALSE, FALSE, NULL,    40, FALSE),
    ('INS_EMP',    'Bảo hiểm NLĐ đóng',           'DEDUCTION', 'SYSTEM',       FALSE, FALSE, FALSE, NULL,    50, TRUE),
    ('UNION',      'Đoàn phí công đoàn',          'DEDUCTION', 'RATE_OF_BASE', FALSE, FALSE, FALSE, NULL,    51, FALSE),
    ('PIT',        'Thuế TNCN',                   'DEDUCTION', 'SYSTEM',       FALSE, FALSE, FALSE, NULL,    52, TRUE),
    ('LATE_FINE',  'Khấu trừ đi muộn/về sớm',     'DEDUCTION', 'FORMULA',      FALSE, FALSE, FALSE, NULL,    53, FALSE),
    ('ADVANCE',    'Tạm ứng',                     'DEDUCTION', 'FIXED',        FALSE, FALSE, FALSE, NULL,    54, FALSE),
    ('INS_ER',     'Bảo hiểm công ty đóng',       'EMPLOYER_COST','SYSTEM',    FALSE, FALSE, FALSE, NULL,    60, TRUE)
ON CONFLICT (code) DO NOTHING;

-- --- Luồng duyệt mặc định --------------------------------------------
INSERT INTO att.approval_flow (id, code, name, request_type, condition_expr, priority) VALUES
    (1, 'LEAVE_SHORT', 'Nghỉ phép <= 2 ngày: quản lý trực tiếp duyệt', 'LEAVE',
        '{"maxDays": 2}'::jsonb, 10),
    (2, 'LEAVE_LONG',  'Nghỉ phép > 2 ngày: quản lý + HR duyệt',       'LEAVE',
        '{"minDays": 2.5}'::jsonb, 20),
    (3, 'OT_DEFAULT',  'Tăng ca: quản lý trực tiếp duyệt',             'OVERTIME', NULL, 10),
    (4, 'ADJ_DEFAULT', 'Giải trình công: quản lý + HR duyệt',          'ADJUSTMENT', NULL, 10),
    (5, 'TRIP_DEFAULT','Công tác: quản lý trực tiếp duyệt',            'BUSINESS_TRIP', NULL, 10)
ON CONFLICT DO NOTHING;
SELECT setval(pg_get_serial_sequence('att.approval_flow','id'), 5, true);

INSERT INTO att.approval_flow_step (flow_id, step_order, step_name, approver_type, is_required, sla_hours) VALUES
    (1, 1, 'Quản lý trực tiếp', 'DIRECT_MANAGER', TRUE, 24),
    (2, 1, 'Quản lý trực tiếp', 'DIRECT_MANAGER', TRUE, 24),
    (2, 2, 'Phòng Nhân sự',     'HR',             TRUE, 24),
    (3, 1, 'Quản lý trực tiếp', 'DIRECT_MANAGER', TRUE, 12),
    (4, 1, 'Quản lý trực tiếp', 'DIRECT_MANAGER', TRUE, 24),
    (4, 2, 'Phòng Nhân sự',     'HR',             TRUE, 24),
    (5, 1, 'Quản lý trực tiếp', 'DIRECT_MANAGER', TRUE, 24)
ON CONFLICT DO NOTHING;

-- --- Tham số hệ thống -------------------------------------------------
INSERT INTO sys.config (config_key, config_value, value_type, group_name, description) VALUES
    ('attendance.duplicate_window_seconds', '60',    'INT',     'ATTENDANCE', 'Bỏ qua punch trùng trong khoảng N giây của cùng nhân viên'),
    ('attendance.pair_strategy',            'FIRST_LAST','STRING','ATTENDANCE','Cách ghép cặp punch: FIRST_LAST | PAIRWISE'),
    ('attendance.night_start',              '22:00', 'TIME',    'ATTENDANCE', 'Giờ bắt đầu ca đêm theo Điều 106 BLLĐ'),
    ('attendance.night_end',                '06:00', 'TIME',    'ATTENDANCE', 'Giờ kết thúc ca đêm'),
    ('attendance.rounding_minutes',         '1',     'INT',     'ATTENDANCE', 'Đơn vị làm tròn phút công (1 = không làm tròn)'),
    ('attendance.rounding_mode',            'FLOOR', 'STRING',  'ATTENDANCE', 'FLOOR | CEIL | HALF_UP - áp dụng cho phút OT'),
    ('attendance.recalc_days_back',         '7',     'INT',     'ATTENDANCE', 'Số ngày quá khứ job tính lại mỗi đêm'),
    ('attendance.missing_punch_policy',     'FLAG',  'STRING',  'ATTENDANCE', 'FLAG = đánh dấu chờ giải trình | ABSENT = tính vắng ngay'),
    ('mobile.max_accuracy_m',               '100',   'INT',     'ATTENDANCE', 'Bỏ qua punch GPS có sai số lớn hơn ngưỡng này'),
    ('mobile.require_photo',                'true',  'BOOLEAN', 'ATTENDANCE', 'Bắt buộc chụp ảnh khi chấm công mobile'),
    ('mobile.block_mock_location',          'true',  'BOOLEAN', 'ATTENDANCE', 'Chặn thiết bị bật giả lập vị trí'),
    ('leave.annual_base_days',              '12',    'INT',     'LEAVE',      'Số ngày phép năm cơ bản - Điều 113 BLLĐ 2019'),
    ('leave.seniority_step_years',          '5',     'INT',     'LEAVE',      'Cứ N năm làm việc được thêm 1 ngày phép - Điều 114'),
    ('leave.carry_over_max_days',           '5',     'INT',     'LEAVE',      'Số ngày phép tối đa được chuyển sang năm sau'),
    ('leave.carry_over_expire_month',       '3',     'INT',     'LEAVE',      'Phép chuyển sang hết hạn cuối tháng N năm sau'),
    ('timesheet.cutoff_day',                '25',    'INT',     'TIMESHEET',  'Ngày chốt công (0 = theo tháng dương lịch)'),
    ('timesheet.standard_days_mode',        'ACTUAL','STRING',  'TIMESHEET',  'FIXED_26 | ACTUAL - cách xác định ngày công chuẩn'),
    ('timesheet.confirm_deadline_days',     '3',     'INT',     'TIMESHEET',  'Số ngày nhân viên được xác nhận/phản hồi bảng công'),
    ('payroll.union_fee_rate',              '0.01',  'DECIMAL', 'PAYROLL',    'Tỷ lệ đoàn phí công đoàn trên lương'),
    ('payroll.reference_salary',            '2340000','DECIMAL','PAYROLL',    'Mức tham chiếu tính trần đóng BHXH/BHYT'),
    ('payroll.rounding_unit',               '1000',  'INT',     'PAYROLL',    'Làm tròn tiền lương đến bội số N đồng'),
    ('security.jwt_access_minutes',         '30',    'INT',     'SECURITY',   'Thời hạn access token'),
    ('security.jwt_refresh_days',           '14',    'INT',     'SECURITY',   'Thời hạn refresh token'),
    ('security.max_failed_login',           '5',     'INT',     'SECURITY',   'Số lần đăng nhập sai trước khi khoá'),
    ('security.lock_minutes',               '15',    'INT',     'SECURITY',   'Thời gian khoá tài khoản')
ON CONFLICT (config_key) DO NOTHING;
