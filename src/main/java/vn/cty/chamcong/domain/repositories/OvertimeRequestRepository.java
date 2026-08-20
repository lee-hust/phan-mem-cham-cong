package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.cty.chamcong.domain.entities.OvertimeRequest;

import java.time.LocalDate;
import java.util.List;

public interface OvertimeRequestRepository extends JpaRepository<OvertimeRequest, Long> {

    @Query("""
            select o from OvertimeRequest o
            where o.employeeId = :employeeId
              and o.status = 'APPROVED'
              and o.workDate between :from and :to
            order by o.workDate asc
            """)
    List<OvertimeRequest> findApproved(@Param("employeeId") Long employeeId,
                                       @Param("from") LocalDate from,
                                       @Param("to") LocalDate to);

    /** Tổng phút tăng ca đã duyệt trong khoảng — dùng kiểm tra hạn mức tháng và năm. */
    @Query("""
            select coalesce(sum(o.approvedMinutes), 0) from OvertimeRequest o
            where o.employeeId = :employeeId
              and o.status = 'APPROVED'
              and o.workDate between :from and :to
            """)
    long sumApprovedMinutes(@Param("employeeId") Long employeeId,
                            @Param("from") LocalDate from,
                            @Param("to") LocalDate to);
}
