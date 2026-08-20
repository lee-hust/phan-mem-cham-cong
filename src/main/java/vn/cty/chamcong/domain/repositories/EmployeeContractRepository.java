package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.cty.chamcong.domain.entities.EmployeeContract;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface EmployeeContractRepository extends JpaRepository<EmployeeContract, Long> {

    List<EmployeeContract> findByEmployeeIdOrderByStartDateDesc(Long employeeId);

    /** Hợp đồng đang hiệu lực tại một ngày — căn cứ tính lương của kỳ. */
    @Query("""
            select c from EmployeeContract c
            where c.employeeId = :employeeId
              and c.status = 'ACTIVE'
              and c.startDate <= :date
              and (c.endDate is null or c.endDate >= :date)
            order by c.startDate desc
            limit 1
            """)
    Optional<EmployeeContract> findEffectiveOn(@Param("employeeId") Long employeeId,
                                               @Param("date") LocalDate date);
}
