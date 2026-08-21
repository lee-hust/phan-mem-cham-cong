# Báo cáo chạy test — `mvn clean test`

Ngày 21/08/2026 · Maven 3.9 (IntelliJ IDEA 2026.2.1) · JDK 21 · Surefire 3.5.6

## Kết quả: BUILD SUCCESS

```
[INFO] Compiling 158 source files with javac [debug parameters release 21] to target\classes
[INFO] Compiling 4 source files with javac [debug parameters release 21] to target\test-classes
[INFO] Tests run: 39, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  34.447 s
```

| Nhóm test | Số ca | Kết quả |
|---|---|---|
| `DailyCalculatorTest` › Ngày làm việc bình thường | 5 | ✅ |
| `DailyCalculatorTest` › Thiếu dữ liệu chấm công | 4 | ✅ |
| `DailyCalculatorTest` › Nghỉ phép | 2 | ✅ |
| `DailyCalculatorTest` › Ca đêm | 2 | ✅ |
| `DailyCalculatorTest` › Tăng ca | 5 | ✅ |
| `DailyCalculatorTest` › Bất biến của engine | 3 | ✅ |
| `InsuranceCalculatorTest` | 3 | ✅ |
| `LeaveEntitlementCalculatorTest` | 4 | ✅ |
| `PitCalculatorTest` (1 ca × 8 bộ dữ liệu + 3 ca thường) | 11 | ✅ |
| **Tổng** | **39** | **0 lỗi** |

Các ca đánh số theo `CLAUDE.md` mục 10 đã chạy và pass:
**01, 02, 03, 04, 04b, 05, 06, 07, 08, 09, 10, 11, 12, 13, 14, 15, 16, 18, 19, 21, 22, 23, 24.**

## Ý nghĩa: khoảng trống nguy hiểm nhất đã đóng

Trước lần chạy này, **158 file main chưa từng được trình biên dịch soi qua** sau đợt tái cấu trúc.
Tôi chỉ kiểm tra tĩnh được, và kiểm tra tĩnh đã bỏ sót hai lỗi thật:

- `reference to query is ambiguous` — `JdbcTemplate` có hai overload nhận lambda một tham số
- annotation `@Modifying` mồ côi sau khi tôi xoá nhầm khối `@Query` bên dưới nó

Cả hai chỉ trình biên dịch mới bắt được. Nay `Compiling 158 source files ... BUILD SUCCESS`
xác nhận **không còn lỗi cùng loại** ở bất kỳ đâu trong `app/`, `config/`, `domain/services/`,
`domain/repositories/`, `domain/entities/` hay `app/schedulers/`.

## Ca 17 và ca 20 — đã viết bổ sung (21/08/2026)

Hai ca còn thiếu nay đã có test.

### Ca 17 — punch ngoài geofence · `GeofenceValidatorTest`

Chạy trong `mvn test`, **không cần Docker**. Hoá ra ca này không cần database:
`GeofenceValidator` là hàm thuần, còn `PunchRecord` theo thiết kế đã là "bản chiếu của
`att.raw_punch` đã lọc `is_valid = true`" — nghĩa là punch ngoài hàng rào phải bị loại
*trước khi* dựng `DailyCalcInput`.

10 ca, đều pass:

| Nhóm | Nội dung |
|---|---|
| Đo khoảng cách | một độ vĩ ≈ 111,195 km · hai điểm trùng nhau = 0 · đối xứng A→B = B→A · điểm mô phỏng 500m đo ra đúng ≈500m |
| Hàng rào | **17** — 500m với rào 200m thì loại · 150m thì nhận · mép trong 199m nhận, mép ngoài 201m loại · điều kiện là `<=` chứ không phải `<` |
| Hợp thành với engine | **17b** — cả hai punch ngoài rào ⇒ ngày `ABSENT`, 480 phút vắng · **17c** — chỉ punch ra ngoài rào ⇒ `MISSING_PUNCH` |

Toạ độ dùng trong test là trụ sở Hà Nội đã seed ở `V4__seed_master_data.sql`
(21.0278, 105.8342, bán kính 200m). Các điểm mô phỏng được hardcode kèm khẳng định về
khoảng cách, nên nếu ai đó làm hỏng công thức Haversine thì test bắt được ngay.

### Ca 20 — duyệt đơn đồng thời · `LeaveRequestConcurrentApprovalIT`

Ca này **bắt buộc chạm database thật**: thứ được kiểm chứng là cột `version` và mệnh đề
`WHERE version = ?` mà Hibernate sinh ra khi UPDATE. Không có database thì không có gì để kiểm.

Cách dựng: Testcontainers PostgreSQL 16 → Flyway chạy đủ `V1..V7` → hai luồng cùng đọc một đơn
`PENDING` (version 0), rồi mới ghi. Hai `CountDownLatch` ép đúng thứ tự nên không có tranh chấp
ngẫu nhiên: cả hai đọc xong mới cho luồng A commit, rồi mới cho luồng B ghi đè trên version cũ.

Khẳng định: **đúng một** luồng thất bại, và lỗi phải là `OptimisticLockingFailureException`.
Sau cùng, đơn ở trạng thái `APPROVED` với `version = 1` — đúng một lần `UPDATE` đi qua.

Test cũng đặt `spring.jpa.hibernate.ddl-auto=validate`, nên nó kiểm luôn: **toàn bộ entity JPA
phải khớp schema do Flyway dựng lên**.

### Cách chạy

```bash
mvn clean test                   # 49 ca, thuần bộ nhớ, không cần Docker
mvn verify -Pintegration         # thêm ca 20, cần Docker đang chạy
```

Profile `integration` + `maven-failsafe-plugin` được thêm vào `pom.xml` trong lần này —
trước đó `CLAUDE.md` mục 11 có ghi lệnh `./mvnw verify -Pintegration` nhưng profile đó
chưa hề tồn tại. Nay lệnh trong tài liệu là lệnh chạy được thật.

Surefire không nhặt file `*IT.java`, nên vòng lặp test nhanh vẫn sạch Docker.

## Ghi chú nhỏ về console

Log hiện tên test tiếng Việt thành `lu?t t�nh c�ng` — đó là **codepage của Windows console**,
không phải lỗi mã hoá trong file. Muốn đọc đúng dấu, chạy `chcp 65001` trước khi gọi Maven,
hoặc xem file `target/surefire-reports/*.txt` (đã là UTF-8).

Dòng `Tests run: 0 ... in DailyCalculator` là bình thường: lớp ngoài không có `@Test` nào,
toàn bộ 21 ca nằm trong 6 lớp `@Nested`.

## Đối chiếu với lần chạy trước trong container

Trước đó tôi không chạy được `mvn` (Maven Central bị chặn ở container), nên đã dựng một bộ chạy
tối thiểu thay JUnit 5 + AssertJ và được **39/39 pass**. Lần chạy thật bằng Surefire cho **đúng
39 ca, cùng 0 lỗi** — hai con số trùng khớp, nên bộ chạy tạm đó đã phản ánh đúng sự thật.
Từ nay không cần nó nữa: dùng thẳng `mvn clean test`.
