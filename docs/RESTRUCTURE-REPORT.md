# Báo cáo tái cấu trúc — `phan-mem-cham-cong`

Ngày 20/08/2026 · thực hiện theo `docs/CONVENTIONS.md` và `docs/MIGRATION-PLAN.md`

---

## 1. Kết quả

| Hạng mục | Trước | Sau |
|---|---|---|
| Triết lý đóng gói | module-first (8 module × 4 tầng) | **layer-first phẳng** như `demo-service` |
| File Java | 111 main + 4 test | **122 main + 4 test** |
| Vị trí mã nguồn | `backend/src/` (pom override `sourceDirectory`) | `src/` ngang hàng `pom.xml` |
| Migration | trùng ở `db/` **và** `src/main/resources/db/migration/` | **một nơi duy nhất**: `services/chamcong/migrations/` |
| Service | 6 lớp `@Service` đơn | 6 interface + 6 `*ServiceImpl` |
| Payload | `record` lẫn lộn `*Request`/`*Summary` | `*Dto` / `*Param` / `*Response` (class Lombok) |
| Lỗi | `BusinessException` + `ErrorCode` | `ExceptionOm` + `ErrorMessageOm` + `BaseErrorMessage` |
| Phân trang | `PageResponse<T>` | `ResponsePage<T, S>` |
| Rác trong repo | `.idea/`, `chamcong.iml`, `target/`, `.env` | đã gỡ, `.gitignore` mở rộng |

Cấu trúc package cuối cùng:

```
vn.cty.chamcong                              1
├── config/                                  4
│   └── security/                            3
├── app/
│   ├── controllers/                         3
│   ├── dtos/                                4
│   │   └── filter/                          2
│   └── response/                            7
└── domain/
    ├── entities/                           22
    ├── enums/                              15
    ├── repositories/                       19
    ├── services/                            6
    │   └── impl/                            6
    ├── calc/                               25
    ├── exceptions/                          5
    └── custom/                        (rỗng)
```

## 2. Kiểm chứng đã chạy

Máy không có Maven nên **chưa biên dịch được**. Đã chạy kiểm tra tĩnh trên toàn bộ 126 file:

| Kiểm tra | Kết quả |
|---|---|
| Khai báo `package` khớp đường dẫn thư mục | 126/126 ✅ |
| Tên type khớp tên file | 126/126 ✅ |
| Không trùng FQCN | ✅ |
| Mọi `import vn.cty.chamcong.*` trỏ tới lớp có thật | ✅ (0 import chết) |
| Mọi lớp nội bộ được dùng đều có import hợp lệ | ✅ (đã tự động bổ sung 34 import ở 18 file) |
| `domain/calc` không import Spring / JPA | ✅ 0 vi phạm |
| Không còn tham chiếu package cũ | ✅ |

**Việc anh cần làm để chốt:** chạy `mvn clean test` — 24 ca kiểm thử engine phải pass y hệt trước.
Đây là lưới an toàn chính; kiểm tra tĩnh không thay được nó.

## 3. Thay đổi PHÁ VỠ hợp đồng API — cần báo frontend

| # | Trước | Sau | Vì sao |
|---|---|---|---|
| 1 | `GET /api/v1/employees` | `GET /api/v1/employee` | `demo-service` dùng tài nguyên số ít |
| 2 | `POST /api/v1/timesheet/recalculate` | `POST /api/v1/timesheet/_recalculate` | hành động không-CRUD mang tiền tố `_` |
| 3 | `{"content":[…],"page":0,"size":20,"totalElements":n,"totalPages":n,"first":true,"last":false}` | `{"data":[…],"metaData":{"page":0,"size":20,"totalPage":n,"total":n}}` | hình dạng `ResponsePage` của `demo-service` |
| 4 | `POST /auth/login` trả `ResponseEntity<TokenResponse>` | trả thẳng `TokenResponse` | controller không bọc `ResponseEntity` |

Mã lỗi (`errorCode`), mã HTTP và cấu trúc Problem Detail **giữ nguyên hoàn toàn** — tên hằng
trong `ErrorMessageOm` trùng khít `ErrorCode` cũ.

## 4. Việc CHƯA làm, cần anh quyết

**Xoá mềm (`deleted` + `@Where`)** — anh đã chọn áp dụng, nhưng tôi dừng lại trước bước này.
Lý do: nó không phải thao tác đổi tên mà là **đổi schema và đổi ngữ nghĩa mọi câu đọc**.
Cần một migration `V6__add_soft_delete.sql` thêm cột `deleted` vào 19 bảng, rồi gắn
`@Where(clause = "deleted = false")` lên 19 entity. Hai bảng `att.raw_punch` và
`att.attendance_daily` phải loại trừ (CLAUDE.md §12 cấm xoá).

Hiện tại `Auditable` đã có sẵn trường `deleted` để dùng khi anh đồng ý — nhưng **chưa entity nào
kế thừa `Auditable`** (trước đó cũng vậy, lớp này vốn đang là code chết). Nói một câu là tôi làm tiếp.

**Ba thư mục không xoá được tự động** (device chặn lệnh xoá, và IntelliJ đang giữ file):

- `_to_delete/` — 263 file: toàn bộ `backend/`, `db/`, `target/`, `chamcong.iml` cũ
- `_backup-20260820/` — 141 file, bản sao nguyên trạng trước khi sửa (115 file Java)
- `.idea/` và `.git/` — `.git` là thư mục hỏng do một lần `git init` thất bại trên ổ mạng

Đóng IntelliJ rồi xoá tay ba thứ này. **Giữ `_backup-20260820/` cho tới khi `mvn test` xanh.**

## 5. Ba chỗ cố ý lệch `demo-service`

| Chỗ | `demo-service` | Ở đây | Lý do |
|---|---|---|---|
| `ErrorMessageOm` | chỉ `NAME("thông điệp")` | thêm trường `HttpStatus` | bỏ đi thì mọi chỗ ném lỗi phải tự nhớ mã HTTP, chắc chắn sẽ trả sai mã và đổi hành vi API |
| `ResponsePage` | ánh xạ ngầm bằng `ModelMapper` | nhận hàm ánh xạ tường minh | ánh xạ theo tên trường quá rủi ro với entity có quan hệ lazy và với số liệu lương |
| `domain/calc`, `config/security` | không có | có | `demo-service` là CRUD thuần, không có engine tính và tự quản JWT |

Ngoài ra **không sao chép**: Spring Boot 2.5/Java 8, SpringFox, `ddl-auto: update`,
`.env` chứa secret trong git, `@Autowired` field injection, `throw new RuntimeException("...")`.
