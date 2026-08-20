package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.cty.chamcong.domain.entities.LeaveRequest;

import java.time.LocalDate;
import java.util.List;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    /** Đơn nghỉ chồng lấn khoảng ngày — dùng để chặn tạo đơn trùng. */
    @Query("""
            select r from LeaveRequest r
            where r.employeeId = :employeeId
              and r.status in ('PENDING', 'APPROVED')
              and r.fromDate <= :to
              and r.toDate >= :from
            """)
    List<LeaveRequest> findOverlapping(@Param("employeeId") Long employeeId,
                                       @Param("from") LocalDate from,
                                       @Param("to") LocalDate to);

    @Query("""
            select count(r) from LeaveRequest r
            where r.status = 'PENDING' and r.fromDate <= :to and r.toDate >= :from
            """)
    long countPendingInPeriod(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
