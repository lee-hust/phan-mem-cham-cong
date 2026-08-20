# CONVENTIONS.md — Chuẩn bố cục & đặt tên

> Chuẩn được rút ra từ `D:\demo-service` (`com.oms.service`, artifact `base-service`)
> và áp dụng cho `D:\phan-mem-cham-cong` (`vn.cty.chamcong`).
>
> **Tài liệu này chỉ quy định KIẾN TRÚC, BỐ CỤC và TÊN GỌI.**
> Toàn bộ luật nghiệp vụ trong `CLAUDE.md` và luồng trong `docs/02-workflows.md`
> giữ nguyên 100%, không sửa một dòng logic nào.

---

## 0. Nguồn của chuẩn

`demo-service` có hai nguồn quy ước, khi mâu thuẫn thì **template thắng**:

| Nguồn | Vai trò |
|---|---|
| `src/main/resources/*_template.mustache` | **Bộ sinh code chính thức** — 5 template: controller, dto, filter, repository, service. Đây là chuẩn được codified. |
| Code viết tay (`ProductController`, `ProductServiceImpl`, …) | Chuẩn đang chạy thực tế. Dùng để bổ sung những gì template chưa nói. |

Ba điểm hai nguồn lệch nhau và quyết định đã chốt:

| Vấn đề | Template | Code viết tay | **Chốt** |
|---|---|---|---|
| Lớp lọc | `app.dtos.filter.<X>Param` | `app.dtos.<X>FilterDto` | `app/dtos/filter/<X>Param` |
| Kiểu trả về controller | `ResponseEntity<T>` | `T` trực tiếp | `T` trực tiếp |
| Service | 1 class `@Service` | interface + `*ServiceImpl` | **interface + `*ServiceImpl`** |
| Inject | `@Autowired` field | `@RequiredArgsConstructor` + `final` | `@RequiredArgsConstructor` + `final` |

---

## 1. Nguyên tắc kiến trúc

**Layer-first phẳng.** Package cấp 1 là *tầng*, không phải *nghiệp vụ*.
Không có `hr/`, `attendance/`, `payroll/`… ở bất kỳ cấp nào của package Java.

```
app        ← vỏ HTTP: controller, dto vào, response ra
   ↓
domain     ← toàn bộ phần còn lại: entity, enum, repository, service, calc, exception
   ↑
config     ← wiring Spring, không chứa nghiệp vụ
```

Quy tắc phụ thuộc:

- `app` → `domain` : **được**
- `domain` → `app` : **được** (service trả thẳng `*Response`, nhận `*Dto` — đúng như demo-service)
- `config` → `domain`, `app` : **được**
- `domain/calc` → bất kỳ thứ gì có Spring/JPA : **CẤM** (xem §4.7)

> Lưu ý: `domain` phụ thuộc ngược lên `app` là điều demo-service làm
> (`ProductService` import `ProductResponse`, `ProductDto`). Chuẩn này giữ nguyên
> để đồng nhất, đổi lại `app/dtos` và `app/response` phải là POJO thuần, không logic.

---

## 2. Bố cục thư mục ở gốc repo

```
phan-mem-cham-cong/
├── .mvn/wrapper/
│   ├── maven-wrapper.jar
│   └── maven-wrapper.properties
├── mvnw                          Maven wrapper (commit vào git)
├── mvnw.cmd
├── pom.xml                       ★ ở gốc, KHÔNG override <sourceDirectory>
├── Dockerfile                    build stage + package stage
├── Jenkinsfile                   pipeline CI
├── docker-compose.yml
├── migrate.sh                    chạy flyway theo service/profile
├── .env.example                  ★ mẫu biến môi trường (KHÔNG commit .env thật)
├── .gitignore
├── README.md
├── CLAUDE.md                     luật nghiệp vụ — giữ nguyên vị trí
├── src/                          ★ NGANG HÀNG pom.xml, không nằm trong backend/
│   ├── main/
│   │   ├── java/vn/cty/chamcong/…
│   │   └── resources/
│   │       ├── application.yml
│   │       └── *_template.mustache
│   └── test/
│       └── java/vn/cty/chamcong/…
├── services/                     ★ migration tổ chức theo service logic
│   └── chamcong/
│       ├── config/
│       │   ├── dev/flyway.conf
│       │   └── prod/flyway.conf
│       └── migrations/
│           ├── V1__schema_core.sql
│           ├── V2__schema_attendance.sql
│           ├── V3__schema_payroll.sql
│           ├── V4__seed_master_data.sql
│           └── V5__seed_admin_user.sql
├── scripts/
│   ├── create-database.sql
│   └── check-db.sql
├── docs/
│   ├── 01-backend-architecture.md
│   ├── 02-workflows.md
│   └── workflows.html
└── postman/
```

### 2.1 Quy tắc đặt tên thư mục & file ngoài Java

| Quy tắc | Đúng | Sai |
|---|---|---|
| Chỉ ASCII, không dấu tiếng Việt, không khoảng trắng | `check-db.sql` | `kiem-tra-db.sql`, `Phần mềm chấm công.iml` |
| Thư mục: chữ thường, một từ hoặc kebab-case | `scripts/`, `services/`, `src/` | `Scripts/`, `src_main/` |
| File script / doc / config: kebab-case chữ thường | `docker-compose.yml`, `01-backend-architecture.md` | `DockerCompose.yml`, `01_kien_truc.md` |
| File hạ tầng theo quy ước công cụ: giữ nguyên | `Dockerfile`, `Jenkinsfile`, `pom.xml`, `README.md`, `CLAUDE.md` | `dockerfile` |
| Tên file tiếng Anh; **nội dung** được viết tiếng Việt | `docs/02-workflows.md` (nội dung tiếng Việt) | `docs/so-do-luong.md` |
| Migration Flyway | `V<n>__snake_case.sql` | `V1-schema.sql`, `v1__Schema.sql` |
| Tài liệu đánh số 2 chữ số | `01-`, `02-`, … `10-` | `1-`, `2-` |

### 2.2 Không bao giờ commit

`target/`, `.idea/`, `*.iml`, `*.iws`, `*.ipr`, `.vscode/`, `build/`, `HELP.md`, `.env`

`.gitignore` lấy nguyên từ `demo-service`, **bổ sung thêm dòng `.env`** —
`demo-service` đang commit `.env` chứa mật khẩu DB, token Telegram và JWT secret thật;
đây là lỗi bảo mật, **không sao chép**.

---

## 3. Cấu trúc package Java

Toàn bộ dưới `vn.cty.chamcong`:

```
vn.cty.chamcong
│
├── MainServiceApplication.java        lớp @SpringBootApplication duy nhất
│
├── config/                           mọi lớp @Configuration
│   ├── AppProperties.java
│   ├── AsyncConfig.java
│   ├── CorsConfig.java
│   ├── JpaConfig.java
│   ├── OpenApiConfig.java
│   ├── SchedulerConfig.java
│   ├── SecurityConfig.java
│   └── security/                     ‡ mở rộng — hạ tầng JWT
│       ├── AppUserPrincipal.java
│       ├── JwtAuthenticationFilter.java
│       └── SecurityUtils.java
│
├── app/                              vỏ HTTP
│   ├── controllers/                  *Controller
│   ├── dtos/                         *Dto  (payload vào)
│   │   └── filter/                   *Param (tham số lọc + phân trang)
│   └── response/                     *Response (payload ra)
│       ├── BaseResponse.java
│       ├── MessageResponse.java
│       └── ResponsePage.java
│
└── domain/
    ├── entities/                     @Entity + @MappedSuperclass
    ├── enums/                        mọi enum
    ├── repositories/                 *Repository (interface JPA)
    ├── services/                     *Service (interface)
    │   └── impl/                     *ServiceImpl (@Service)
    ├── calc/                         ‡ mở rộng — engine tính thuần Java
    ├── exceptions/                   ErrorMessageOm, ExceptionOm, handler
    └── custom/                       annotation @ValidX + XValidator
```

### 3.1 Ba chỗ mở rộng so với `demo-service` (‡)

`demo-service` là service CRUD đơn giản, không có ba thứ mà `phan-mem-cham-cong` bắt buộc phải có.
Ba package dưới đây là **phần bổ sung có lý do**, mọi thứ khác bám sát 100%:

| Package | Vì sao demo-service không có | Vì sao chamcong phải có |
|---|---|---|
| `domain/calc/` | Không có logic tính toán, chỉ CRUD | 34 lớp engine tính công / thuế / bảo hiểm / quỹ phép. `CLAUDE.md` quy định engine **không được import Spring** để unit test chạy không cần context. Nhét vào `domain/services/` sẽ phá luật đó và phá 4 file test hiện có. |
| `config/security/` | Uỷ quyền toàn bộ auth cho SSO service qua header `OmsHeader.enterpriseId` | Tự phát hành và xác thực JWT, có filter + principal + phân quyền theo phạm vi dữ liệu |
| `domain/repositories/` chứa thêm `*Specifications`, `*View` | Chỉ dùng `@Query` chuỗi | Cần Specification động cho phân quyền dữ liệu và projection cho view |

Nếu anh muốn **tuyệt đối không mở rộng**, phương án thay thế duy nhất là
đặt `domain/calc/*` vào `domain/services/` — nhưng khi đó phải bỏ luật
"domain không import Spring" và sửa 4 test class. Không khuyến nghị.

### 3.2 Package **không** được tạo

`hr`, `sys`, `attendance`, `schedule`, `request`, `timesheet`, `payroll`, `common`, `api`,
`application`, `infrastructure`, `dto` (số ít), `util`, `helper`, `manager`, `core`, `base`.

---

## 4. Quy ước đặt tên trong Java

### 4.1 Tổng quan hậu tố

| Loại | Package | Mẫu tên | Ví dụ |
|---|---|---|---|
| Entity JPA | `domain/entities` | `<Danh từ số ít>` — **không hậu tố** | `Employee`, `LeaveRequest`, `AttendanceDaily` |
| Entity trùng tên value object | `domain/entities` | `<Tên>Entity` | `AttributeEntity` (vì `Attribute` là VO jsonb) |
| Enum | `domain/enums` | `<Danh từ>` | `RequestStatus`, `PunchSource`, `DataScope` |
| Repository | `domain/repositories` | `<Entity>Repository` | `EmployeeRepository` |
| Specification | `domain/repositories` | `<Chủ đề>Specifications` | `DataScopeSpecifications` |
| Projection | `domain/repositories` | `<Chủ đề>View` | `ApprovedLeaveDayView` |
| Service interface | `domain/services` | `<Chủ đề>Service` | `EmployeeService` |
| Service impl | `domain/services/impl` | `<Chủ đề>ServiceImpl` | `EmployeeServiceImpl` |
| Controller | `app/controllers` | `<Tài nguyên>Controller` | `EmployeeController` |
| Payload vào | `app/dtos` | `<Chủ đề>Dto` | `EmployeeDto`, `LeaveRequestDto` |
| Tham số lọc | `app/dtos/filter` | `<Chủ đề>Param` | `EmployeeParam`, `TimesheetParam` |
| Payload ra | `app/response` | `<Chủ đề>Response` | `EmployeeResponse` |
| Config | `config` | `<Mối quan tâm>Config` | `SecurityConfig`, `AsyncConfig` |
| Annotation validate | `domain/custom` | `Valid<Chủ đề>` | `ValidImagesList` |
| Validator | `domain/custom` | `<Chủ đề>Validator` | `ImagesListValidator` |
| Engine tính | `domain/calc` | `<Chủ đề>Calculator` | `DailyCalculator`, `PitCalculator` |
| Input/output engine | `domain/calc` | `<Chủ đề>Input` / `<Chủ đề>Result` / `<Chủ đề>Spec` | `DailyCalcInput`, `DailyCalcResult`, `ShiftSpec` |
| Test | mirror package của lớp được test | `<Lớp>Test` | `DailyCalculatorTest` |

### 4.2 Quy tắc chung về tên

- Tiếng Anh, `PascalCase` cho class, `camelCase` cho field/method.
- **Một class = một file**, tên file trùng tên class.
- Không viết tắt tự chế: `EmployeeContract` chứ không `EmpContract`; `Configuration` viết đủ hoặc dùng `Config` như hậu tố chuẩn.
- Trường collection đặt tiền tố `list`: `listProductVariants`, `listAttributeValues`
  (quy ước riêng của demo-service — giữ nguyên: `listLeaveRequestDays`, `listShiftBreaks`).
- Hằng số enum: `SCREAMING_SNAKE_CASE`.
- Tên bảng/cột: `snake_case` số ít; bảng nối `rel_<a>_<b>`.
- Tên biến service trong controller: `<entity camelCase>Service` — `private final EmployeeService employeeService;`

### 4.3 Controller

```java
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/employee")
public class EmployeeController {

  private final EmployeeService employeeService;

  @PostMapping
  public EmployeeResponse createEmployee(@RequestBody @Valid EmployeeDto employeeDto) { … }

  @GetMapping("/{id}")
  public EmployeeResponse getEmployeeById(@PathVariable Long id) { … }

  @GetMapping
  public ResponsePage<Employee, EmployeeResponse> getAllEmployees(
      @ModelAttribute EmployeeParam employeeParam, Pageable pageable) { … }

  @PutMapping("/{id}")
  public EmployeeResponse updateEmployee(@PathVariable Long id,
                                         @RequestBody @Valid EmployeeDto employeeDto) { … }

  @DeleteMapping("/{id}")
  public MessageResponse deleteEmployee(@PathVariable Long id) { … }

  @DeleteMapping("/_bulk")
  public MessageResponse deleteEmployees(@RequestBody Long[] ids) { … }
}
```

Quy tắc URL:

| Quy tắc | Ví dụ |
|---|---|
| Base path `/api/v1/<tài-nguyên-số-ít-chữ-thường>` | `/api/v1/employee`, `/api/v1/leave-request` |
| Tài nguyên nhiều từ dùng kebab-case | `/api/v1/attendance-daily` |
| Hành động không CRUD dùng tiền tố `_` | `/_bulk`, `/_recalculate`, `/_approve`, `/_close` |
| Tên method = `<động từ><Tài nguyên>` | `createEmployee`, `getEmployeeById`, `getAllEmployees` |
| Không nhét logic vào controller, trừ chuẩn hoá tham số sort | như `ProductController` của demo-service |

### 4.4 Service

Luôn tách đôi:

```java
// domain/services/EmployeeService.java
public interface EmployeeService {
  EmployeeResponse createEmployee(EmployeeDto dto);
  EmployeeResponse updateEmployee(Long id, EmployeeDto dto);
  EmployeeResponse getEmployeeById(Long id);
  ResponsePage<Employee, EmployeeResponse> getAllEmployees(EmployeeParam param, Pageable pageable);
  MessageResponse deleteEmployee(Long id);
  MessageResponse deleteEmployees(Long[] ids);
}
```

```java
// domain/services/impl/EmployeeServiceImpl.java
@Slf4j
@Service
@RequiredArgsConstructor
public class EmployeeServiceImpl implements EmployeeService {

  private final EmployeeRepository employeeRepository;
  private final DepartmentRepository departmentRepository;

  @Override
  @Transactional
  public EmployeeResponse createEmployee(EmployeeDto dto) { … }

  private EmployeeResponse convertToEmployeeResponse(Employee employee) { … }
}
```

- `@Transactional` (của `org.springframework.transaction.annotation`) đặt ở **impl**, chỉ trên method ghi.
- Method đọc không gắn `@Transactional`.
- Hàm chuyển đổi entity → response là `private convertTo<X>Response(...)`, đặt cuối class.
- Không có `@Autowired` field. Dependency là `private final`, inject qua `@RequiredArgsConstructor`.
- Không gọi repository của "module khác" là khái niệm **không còn tồn tại** — layout phẳng, mọi service được gọi mọi repository. Bù lại: một service chỉ được sửa entity thuộc phạm vi tên nó.

### 4.5 Repository

```java
@Repository
public interface EmployeeRepository extends JpaRepository<Employee, Long> {

  Optional<Employee> findByIdAndBranchId(Long id, Long branchId);

  List<Employee> findByIdIn(List<Long> ids);

  @Query("SELECT e FROM Employee e WHERE "
      + "(:keyword IS NULL OR LOWER(TRIM(e.fullName)) LIKE %:keyword%) AND "
      + "(:departmentId IS NULL OR e.department.id = :departmentId)")
  Page<Employee> filterEmployee(@Param("keyword") String keyword,
                               @Param("departmentId") Long departmentId,
                               Pageable pageable);
}
```

- Interface, `@Repository`, extends `JpaRepository<Entity, Long>`.
- Query lọc đặt tên `filter<Entity>`, mọi tham số `@Param`, mọi điều kiện theo mẫu `(:x IS NULL OR …)`.
- Không viết native query trừ khi bắt buộc; khi bắt buộc phải ghi comment lý do.

### 4.6 DTO / Param / Response

```java
// app/dtos/EmployeeDto.java
@Data @AllArgsConstructor @NoArgsConstructor
public class EmployeeDto {
  @NotBlank(message = "Full name is required")
  @Size(min = 1, max = 225, message = "Full name must be less than 225 characters")
  private String fullName;
  …
}
```

```java
// app/dtos/filter/EmployeeParam.java
@Getter @Setter
public class EmployeeParam {
  private String keyword;
  private Long departmentId;
  private String startDate;
  private String endDate;
  private String sortField;
  private String sortOrder;
}
```

```java
// app/response/EmployeeResponse.java
@Data @AllArgsConstructor @NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class EmployeeResponse extends BaseResponse {
  private Long id;
  private String fullName;
  private DepartmentResponse department;
}
```

Ba lớp dùng chung ở `app/response`, **copy nguyên từ demo-service**:

| Lớp | Nội dung |
|---|---|
| `BaseResponse` | abstract, hai trường `createdAt` / `updatedAt`, `@JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")` |
| `ResponsePage<T, S>` | `{ data: [...], metaData: { page, size, totalPage, total } }` |
| `MessageResponse` | `@Builder`, một trường `message` |

Quy tắc:

- Mọi message validate viết **tiếng Anh**, dạng `"<Field> is required"` / `"<Field> must be …"`.
- Validate liên trường dùng `@AssertTrue` với method `is<Điều kiện>()` trong `*Dto`
  (như `isCoverImagePresent()` của demo-service), hoặc annotation riêng trong `domain/custom`.
- `*Response` **không** lộ entity JPA có quan hệ lazy; luôn map sang `*Response` con.
- `*Param` luôn có `keyword`, `sortField`, `sortOrder`.

### 4.7 `domain/calc` — engine tính thuần

Luật cứng, không có ngoại lệ:

- **Không** import `org.springframework.*`, `jakarta.persistence.*`, `lombok.extern.*`.
- Chỉ nhận và trả `record` / POJO khai báo trong chính `domain/calc`.
- Không đọc DB, không đọc config, không log qua framework.
- Mọi tham số cấu hình đi vào qua một `record` (`CalcConfig`, `InsurancePolicy`, `TaxSetting`).
- Lớp cầu nối giữa Spring và engine là `*Service` ở `domain/services` — nó đọc DB, dựng record,
  gọi calculator, ghi kết quả. Calculator không biết Spring tồn tại.
- Mỗi calculator phải có `<Tên>Test` tương ứng ở `src/test`.

### 4.8 Entity

```java
@Entity
@Getter @Setter @AllArgsConstructor @NoArgsConstructor
@Table(name = "employee", schema = "org")
@Where(clause = "deleted = false")
public class Employee extends Auditable {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id")
  private Long id;

  @Column(name = "full_name")
  private String fullName;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "department_id")
  @JsonBackReference
  private Department department;

  @OneToMany(mappedBy = "employee", fetch = FetchType.LAZY,
      cascade = {CascadeType.PERSIST, CascadeType.MERGE, CascadeType.REFRESH, CascadeType.DETACH})
  @JsonManagedReference
  private List<EmployeeContract> listEmployeeContracts;
}
```

- Dùng `@Getter @Setter @AllArgsConstructor @NoArgsConstructor`, **không dùng `@Data`** trên entity
  (tránh `equals`/`hashCode` chạm vào quan hệ lazy).
- `@Column(name = ...)` khai báo tường minh cho **mọi** trường.
- Khoá chính luôn `Long id` + `GenerationType.IDENTITY`.
- Quan hệ: `@ManyToOne` mặc định `LAZY` + `@JsonBackReference`; `@OneToMany` + `@JsonManagedReference`.
- Cascade mặc định `{PERSIST, MERGE, REFRESH, DETACH}` — **không dùng `CascadeType.ALL`** ngoại trừ quan hệ sở hữu chặt.
- Không đổi 4 schema DB hiện có (`sys`, `org`, `att`, `pay`) — khai báo qua `@Table(schema = "...")`.
  Package phẳng không kéo theo schema phẳng.

### 4.9 Xoá mềm

Mọi entity nghiệp vụ đều có:

| Thành phần | Quy định |
|---|---|
| Cột | `deleted BOOLEAN NOT NULL DEFAULT FALSE` |
| Trường | `private Boolean deleted;` (đặt trong `Auditable`) |
| Đọc | `@Where(clause = "deleted = false")` trên class entity |
| Xoá | service set `deleted = true` rồi `save`, trả `MessageResponse` |
| Xoá hàng loạt | endpoint `DELETE /_bulk` nhận `Long[] ids` |

`Auditable` (`@MappedSuperclass`) chứa `createdAt` (`@CreationTimestamp`, `updatable = false`),
`updatedAt` (`@UpdateTimestamp`), `deleted`. Đây là điều chỉnh so với demo-service —
demo-service lặp ba trường này ở từng entity; gom vào `Auditable` cho 45 entity là bắt buộc.

**Ngoại lệ tuyệt đối:** bảng ghi nhận sự kiện chấm công (`RawPunch`) và bảng công đã chốt
(`AttendanceDaily` khi `locked = true`) **không được xoá mềm cũng không được xoá cứng** —
theo `CLAUDE.md` §12. Hai entity này không mang `@Where`.

### 4.10 Lỗi

`demo-service` dùng thư viện nội bộ `com.ommanisoft.common` (`ExceptionOm`, `BaseErrorMessage`,
`FnCommon`, `OmsHeader`) nằm trên GitLab riêng. `phan-mem-cham-cong` **không** có quyền truy cập
repo đó, nên tự khai báo lại đúng hợp đồng ấy trong `domain/exceptions`:

```
domain/exceptions/
├── BaseErrorMessage.java        interface { String val(); }
├── ErrorMessageOm.java          enum implements BaseErrorMessage  ← gom TOÀN BỘ mã lỗi
├── ExceptionOm.java             RuntimeException + HttpStatus + BaseErrorMessage
├── AttendanceLockedException.java   ngoại lệ riêng, engine calc ném ra
└── GlobalExceptionHandler.java  @RestControllerAdvice
```

```java
public enum ErrorMessageOm implements BaseErrorMessage {
  SUCCESS("Success"),
  EMPLOYEE_NOT_FOUND("Employee not found"),
  EMPLOYEE_ALREADY_EXISTS("Employee already exists"),
  ATTENDANCE_LOCKED("Attendance period is locked"),
  LEAVE_BALANCE_NOT_ENOUGH("Leave balance is not enough"),
  …
}
```

- Đặt tên hằng: `<ĐỐI_TƯỢNG>_<TÌNH_HUỐNG>` — `_NOT_FOUND`, `_ALREADY_EXISTS`, `_NOT_VALID`, `_LOCKED`.
- Ném lỗi: `throw new ExceptionOm(HttpStatus.NOT_FOUND, ErrorMessageOm.EMPLOYEE_NOT_FOUND);`
- **Cấm** `throw new RuntimeException("...")` với chuỗi tự do (demo-service có vi phạm ở
  `ProductServiceImpl.createProduct` — không sao chép lỗi này).
- `BusinessException` và `ErrorCode` hiện tại bị thay thế hoàn toàn.

---

## 5. Định dạng code

| Quy tắc | Giá trị |
|---|---|
| Formatter | google-java-format (mặc định) |
| Thụt lề | 2 dấu cách, không tab |
| Độ dài dòng | 100 ký tự |
| Import | sắp xếp tự động, **không** dùng wildcard `.*` |
| Encoding | UTF-8, xuống dòng LF |
| Xuống dòng cuối file | có |

Bật trong IntelliJ: Settings → Editor → Code Style → Java → Scheme: *GoogleStyle*, hoặc cài plugin
*google-java-format* rồi bật "Reformat on save".

---

## 6. Cấu hình & hạ tầng

### 6.1 `application.yml`

- Mọi giá trị môi trường lấy qua `${TÊN_BIẾN:mặc-định}`, **không hardcode**.
- `spring.application.name` viết HOA có gạch: `CHAM-CONG-SERVICE`.
- `server.port: ${PORT:8080}`.
- HikariCP khai báo tường minh `connection-timeout`, `maximum-pool-size`, `max-lifetime`.
- **`spring.jpa.hibernate.ddl-auto: validate`** — demo-service dùng `update`; đây là điểm
  **không sao chép**, vì `phan-mem-cham-cong` quản lý schema bằng Flyway (`CLAUDE.md` §9.4).

### 6.2 Biến môi trường

`SCREAMING_SNAKE_CASE`, gom trong `.env.example` (commit) và `.env` (không commit):

```
PORT=8080
ENVIRONMENT=DEV
POSTGRESQL_DATABASE_URL=jdbc:postgresql://localhost:5432/chamcong
POSTGRESQL_USERNAME=
POSTGRESQL_PASSWORD=
DB_CONNECTION_TIMEOUT=5000
DB_MAX_POOL_SIZE=100
DB_MAX_LIFETIME=1000000
JWT_SECRET=
JWT_EXPIRATION_MS=86400000
JWT_REFRESH_SECRET=
JWT_REFRESH_EXPIRATION_MS=864000000
ASYNC_CORE_POOL_SIZE=3
SERVICE_NAME=CHAM-CONG-SERVICE
```

### 6.3 Migration

Theo mô hình `services/<service>/…` của demo-service:

```
services/chamcong/config/dev/flyway.conf
services/chamcong/config/prod/flyway.conf
services/chamcong/migrations/V<n>__<mo_ta_snake_case>.sql
```

- `flyway.conf` chỉ chứa `flyway.user`, `flyway.password`, `flyway.schemas`, `flyway.url`,
  `flyway.locations=filesystem:services/chamcong/migrations`.
  **Không commit mật khẩu thật** — dùng placeholder, giá trị thật nạp từ CI/biến môi trường.
- Chạy: `./migrate.sh chamcong dev` hoặc `./migrate.sh all dev`.
- `pom.xml` khai báo `flyway-maven-plugin` trong profile `dev`, `execution.id` = tên service.
- Migration đã chạy trên môi trường thật thì **không sửa**, chỉ thêm file `V<n+1>__`.
- **Chỉ một nơi chứa migration.** Thư mục `db/` ở gốc và `src/main/resources/db/migration/`
  hiện đang trùng nhau y hệt — cả hai bị xoá.

### 6.4 Docker & CI

- `Dockerfile` hai giai đoạn: `maven:…-alpine AS build` → `openjdk:…-alpine`. Đổi base image
  sang bản Java 21 (`maven:3.9-eclipse-temurin-21` / `eclipse-temurin:21-jre-alpine`) — demo-service
  đang ở Java 8, chỉ sao chép **cấu trúc** hai giai đoạn, không sao chép phiên bản.
- `pom.xml` đặt `<finalName>chamcong.service</finalName>` để tên jar cố định, `Dockerfile` copy theo tên đó.
- `docker-compose.yml`: đặt `container_name` khớp tên service, `mem_limit`, `restart: always`,
  `logging` giới hạn `max-size` / `max-file`, mạng ngoài dùng chung.
- `Jenkinsfile`: stage `Build` → `Remove Old Container` → `Remove Old Image`, `post { always { … } }`
  gửi thông báo. Sửa lỗi copy-paste của demo-service: stage "Remove Old Image" đang gọi
  `docker container prune` thay vì `docker image prune`.

---

## 7. Những gì của `demo-service` **không** sao chép

| Điểm | Lý do |
|---|---|
| Spring Boot 2.5.4, Java 8/16, `javax.*` | chamcong đang ở Spring Boot 3.5 / Java 21 / `jakarta.*` — chuẩn này lấy **bố cục và tên gọi**, không lấy phiên bản |
| SpringFox / `@EnableSwagger2` | đã ngừng phát triển, không chạy với Boot 3; giữ `springdoc-openapi` hiện có, class vẫn tên `OpenApiConfig` |
| `ModelMapper` + `FnCommon.copyProperties` | ánh xạ ngầm theo tên trường rất dễ sai với 45 entity và quy tắc lương; viết `convertTo<X>Response` tường minh |
| `ddl-auto: update` | Flyway là nguồn sự thật của schema |
| `.env` chứa secret thật trong git | lỗi bảo mật |
| `@Autowired` field injection (trong template) | dùng constructor injection |
| `throw new RuntimeException("Category not found")` | luôn dùng `ExceptionOm` + `ErrorMessageOm` |
| CORS `allowedOrigins("*")` cho mọi path | hệ thống có JWT và dữ liệu nhân sự; giới hạn origin theo biến môi trường |
| `spring.main.allow-bean-definition-overriding: true` | che giấu xung đột bean |

---

## 8. Bảng tra nhanh: cũ → mới

| Khái niệm cũ (`phan-mem-cham-cong`) | Khái niệm mới |
|---|---|
| `<module>/api/` | `app/controllers/` |
| `<module>/api/dto/` (request) | `app/dtos/` + `app/dtos/filter/` |
| `<module>/api/dto/` (response) | `app/response/` |
| `<module>/application/` | `domain/services/` + `domain/services/impl/` |
| `<module>/domain/` (@Entity) | `domain/entities/` |
| `<module>/domain/` (enum) | `domain/enums/` |
| `<module>/domain/calc/` | `domain/calc/` |
| `<module>/infrastructure/` | `domain/repositories/` |
| `common/config/` | `config/` |
| `common/security/` | `config/security/` (+ enum sang `domain/enums/`) |
| `common/exception/` | `domain/exceptions/` |
| `common/dto/PageResponse` | `app/response/ResponsePage` |
| `common/entity/Auditable` | `domain/entities/Auditable` |
| `*Request` (record) | `*Dto` (class, Lombok `@Data`) |
| `*Summary` (record) | `*Response` (class, Lombok `@Data`) |
| `BusinessException` + `ErrorCode` | `ExceptionOm` + `ErrorMessageOm` |
| `backend/src/` | `src/` |
| `db/` + `src/main/resources/db/migration/` | `services/chamcong/migrations/` |

Ánh xạ chi tiết từng file: xem `docs/MIGRATION-PLAN.md`.
