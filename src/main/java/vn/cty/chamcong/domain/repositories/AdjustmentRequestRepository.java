package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.cty.chamcong.domain.entities.AdjustmentRequest;

import java.time.LocalDate;
import java.util.List;

public interface AdjustmentRequestRepository extends JpaRepository<AdjustmentRequest, Long> {

    @Query("""
            select a from AdjustmentRequest a
            where a.employeeId = :employeeId
              and a.status = 'APPROVED'
              and a.workDate between :from and :to
            order by a.workDate asc, a.id desc
            """)
    List<AdjustmentRequest> findApproved(@Param("employeeId") Long employeeId,
                                         @Param("from") LocalDate from,
                                         @Param("to") LocalDate to);
}
