package vn.cty.chamcong.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import vn.cty.chamcong.domain.entities.LeaveRequest;
import vn.cty.chamcong.domain.enums.RequestStatus;
import vn.cty.chamcong.domain.repositories.LeaveRequestRepository;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Ca 20 của bộ kiểm thử bắt buộc — CLAUDE.md mục 10:
 * hai request duyệt cùng một đơn nghỉ tại cùng thời điểm thì <b>đúng một</b> cái thành công,
 * cái còn lại phải nhận {@code OptimisticLockException}.
 *
 * <p>Ca này bắt buộc phải chạm database thật: điều bảo vệ ở đây là cột {@code version} và
 * mệnh đề {@code WHERE version = ?} mà Hibernate sinh ra khi UPDATE. Không có database thì
 * không có gì để kiểm chứng.
 *
 * <p>Chạy bằng: {@code ./mvnw verify -Pintegration} (cần Docker đang chạy).
 * Surefire trong {@code mvn test} KHÔNG nhặt file {@code *IT.java}, nên vòng lặp test nhanh
 * vẫn không cần Docker.
 */
@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
// Tat transaction bao quanh cua @DataJpaTest: test nay tu quan ly hai transaction rieng biet.
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@DisplayName("Duyệt đơn nghỉ đồng thời — khoá lạc quan")
class LeaveRequestConcurrentApprovalIT {

    @Container
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("chamcong")
                    .withUsername("chamcong")
                    .withPassword("chamcong");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        // Database container hoan toan trong -> phai chay day du V1..V7, khong duoc baseline o V4.
        registry.add("spring.flyway.baseline-version", () -> "0");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
        registry.add("spring.flyway.schemas", () -> "sys,org,att,pay");
        registry.add("spring.flyway.default-schema", () -> "sys");
        // Giu dung cau hinh that cua ung dung: entity phai khop schema do Flyway dung len.
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        // application.yml co ${JWT_SECRET} khong kem gia tri mac dinh; slice test nay khong dung
        // JWT nhung placeholder van phai giai duoc, neu khong context se khong khoi tao.
        registry.add("JWT_SECRET", () -> "integration-test-only-not-a-real-secret-0000000000");
    }

    private static final String REQUEST_NO = "NP2608-9020";
    private static final String EMPLOYEE_CODE = "IT9020";

    @Autowired private DataSource dataSource;
    @Autowired private LeaveRequestRepository repository;
    @Autowired private PlatformTransactionManager txManager;

    private JdbcTemplate jdbc;
    private TransactionTemplate tx;
    private long leaveRequestId;

    @BeforeEach
    void seedOnePendingRequest() {
        jdbc = new JdbcTemplate(dataSource);
        tx = new TransactionTemplate(txManager);

        cleanUp();

        Long leaveTypeId = jdbc.queryForObject(
                "SELECT id FROM att.leave_type WHERE code = 'ANNUAL'", Long.class);
        assertThat(leaveTypeId)
                .as("V4__seed_master_data.sql phai co san loai nghi ANNUAL")
                .isNotNull();

        Long employeeId = jdbc.queryForObject("""
                INSERT INTO org.employee (company_id, employee_code, full_name, hire_date)
                VALUES (1, ?, 'Nhan vien kiem thu khoa lac quan', DATE '2020-01-01')
                RETURNING id
                """, Long.class, EMPLOYEE_CODE);

        leaveRequestId = jdbc.queryForObject("""
                INSERT INTO att.leave_request (
                    request_no, employee_id, leave_type_id,
                    from_date, to_date, total_days, reason, status, submitted_at)
                VALUES (?, ?, ?, DATE '2026-09-01', DATE '2026-09-01', 1.00,
                        'Nghi phep nam', 'PENDING', now())
                RETURNING id
                """, Long.class, REQUEST_NO, employeeId, leaveTypeId);

        // Moc xuat phat: don dang cho duyet, version = 0.
        assertThat(jdbc.queryForObject(
                "SELECT version FROM att.leave_request WHERE id = ?", Long.class, leaveRequestId))
                .isZero();
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM att.leave_request WHERE request_no = ?", REQUEST_NO);
        jdbc.update("DELETE FROM org.employee WHERE employee_code = ?", EMPLOYEE_CODE);
    }

    @Test
    @DisplayName("20 — hai người duyệt cùng lúc: đúng một thành công, người kia nhận OptimisticLockException")
    void concurrentApprovalLetsExactlyOneWin() throws Exception {
        // Ca hai "request" doc don khi version van con la 0, roi moi ghi.
        CountDownLatch bothHaveRead = new CountDownLatch(2);
        CountDownLatch firstHasCommitted = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Void> approverA = pool.submit(() -> {
                tx.executeWithoutResult(status -> {
                    LeaveRequest r = load();
                    signalAndWait(bothHaveRead);
                    approve(r, 101L);
                });
                firstHasCommitted.countDown();
                return null;
            });

            Future<Void> approverB = pool.submit(() -> {
                tx.executeWithoutResult(status -> {
                    LeaveRequest r = load();          // van doc duoc version = 0
                    signalAndWait(bothHaveRead);
                    await(firstHasCommitted);         // de A commit truoc
                    approve(r, 202L);                 // ghi de tren version da cu -> that bai
                });
                return null;
            });

            List<Throwable> failures = new ArrayList<>();
            for (Future<Void> f : List.of(approverA, approverB)) {
                try {
                    f.get(60, TimeUnit.SECONDS);
                } catch (java.util.concurrent.ExecutionException e) {
                    failures.add(e.getCause());
                }
            }

            assertThat(failures)
                    .as("phai co dung mot nguoi that bai, khong phai ca hai cung thanh cong")
                    .hasSize(1);
            assertThat(failures.get(0))
                    .as("nguoi thua phai nhan dung loai loi khoa lac quan")
                    .isInstanceOf(OptimisticLockingFailureException.class);
        } finally {
            pool.shutdownNow();
        }

        // Trang thai cuoi cung: duyet dung mot lan, version tang dung mot buoc.
        LeaveRequest saved = repository.findById(leaveRequestId).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(RequestStatus.APPROVED);
        assertThat(saved.getVersion())
                .as("version phai la 1: chi mot lan UPDATE di qua")
                .isEqualTo(1L);
        assertThat(saved.getCompletedAt()).isNotNull();
    }

    // ------------------------------------------------------------------

    private LeaveRequest load() {
        LeaveRequest r = repository.findById(leaveRequestId).orElseThrow();
        assertThat(r.getStatus()).isEqualTo(RequestStatus.PENDING);
        return r;
    }

    private void approve(LeaveRequest r, long approverId) {
        r.setStatus(RequestStatus.APPROVED);
        r.setCompletedAt(java.time.OffsetDateTime.now());
        r.setCreatedBy(approverId);
        repository.saveAndFlush(r);
    }

    private static void signalAndWait(CountDownLatch latch) {
        latch.countDown();
        await(latch);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(30, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Qua thoi gian cho — test bi treo, khong phai loi nghiep vu");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
