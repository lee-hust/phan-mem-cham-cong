package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.cty.chamcong.domain.entities.LeaveRequestDay;

import java.time.LocalDate;
import java.util.List;

public interface LeaveRequestDayRepository extends JpaRepository<LeaveRequestDay, Long> {

    /**
     * Các ngày nghỉ đã được duyệt của một nhân viên trong khoảng ngày, kèm loại nghỉ.
     * Chỉ lấy dòng thuộc đơn ở trạng thái APPROVED.
     */
    @Query("""
            select new vn.cty.chamcong.domain.repositories.ApprovedLeaveDayView(
                d.requestId, r.leaveTypeId, d.leaveDate, d.session, d.dayFraction, d.leaveMinutes)
            from LeaveRequestDay d
            join LeaveRequest r on r.id = d.requestId
            where r.employeeId = :employeeId
              and r.status = 'APPROVED'
              and d.leaveDate between :from and :to
            order by d.leaveDate asc
            """)
    List<ApprovedLeaveDayView> findApproved(@Param("employeeId") Long employeeId,
                                            @Param("from") LocalDate from,
                                            @Param("to") LocalDate to);

    List<LeaveRequestDay> findByRequestIdOrderByLeaveDateAsc(Long requestId);

    void deleteByRequestId(Long requestId);
}
