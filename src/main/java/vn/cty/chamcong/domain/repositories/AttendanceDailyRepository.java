package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.cty.chamcong.domain.entities.AttendanceDaily;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AttendanceDailyRepository extends JpaRepository<AttendanceDaily, Long> {

    Optional<AttendanceDaily> findByEmployeeIdAndWorkDate(Long employeeId, LocalDate workDate);

    List<AttendanceDaily> findByEmployeeIdAndWorkDateBetweenOrderByWorkDateAsc(
            Long employeeId, LocalDate from, LocalDate to);

    List<AttendanceDaily> findByWorkDateBetweenAndEmployeeIdIn(
            LocalDate from, LocalDate to, List<Long> employeeIds);

    @Query("""
            select d from AttendanceDaily d
            where d.workDate between :from and :to
              and d.hasViolation = true
            order by d.workDate asc, d.employeeId asc
            """)
    List<AttendanceDaily> findViolations(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Khoá toàn bộ ngày công của một kỳ. Chỉ được gọi từ TimesheetLockService. */
    @Modifying
    @Query("""
            update AttendanceDaily d set d.locked = true
            where d.companyId = :companyId and d.workDate between :from and :to
            """)
    int lockPeriod(@Param("companyId") Long companyId,
                   @Param("from") LocalDate from,
                   @Param("to") LocalDate to);

    @Modifying
    @Query("""
            update AttendanceDaily d set d.locked = false
            where d.companyId = :companyId and d.workDate between :from and :to
            """)
    int unlockPeriod(@Param("companyId") Long companyId,
                     @Param("from") LocalDate from,
                     @Param("to") LocalDate to);

    @Query("select count(d) from AttendanceDaily d "
            + "where d.workDate between :from and :to and d.status = 'MISSING_PUNCH'")
    long countMissingPunch(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
