package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.cty.chamcong.domain.entities.RawPunch;

import java.time.Instant;
import java.util.List;

public interface RawPunchRepository extends JpaRepository<RawPunch, Long> {

    boolean existsByDedupeHash(String dedupeHash);

    /**
     * Punch hợp lệ của một nhân viên trong một khoảng thời gian tuyệt đối.
     *
     * <p>Lọc theo {@code punchTime} chứ không theo {@code workDate}: như vậy PostgreSQL cắt được
     * partition theo tháng, và ca đêm vẫn lấy đúng cả những punch rơi sang ngày lịch kế tiếp.
     */
    @Query("""
            select p from RawPunch p
            where p.employeeId = :employeeId
              and p.valid = true
              and p.punchTime >= :from
              and p.punchTime <= :to
            order by p.punchTime asc
            """)
    List<RawPunch> findValidInRange(@Param("employeeId") Long employeeId,
                                    @Param("from") Instant from,
                                    @Param("to") Instant to);

    @Query("""
            select p from RawPunch p
            where p.employeeId in :employeeIds
              and p.valid = true
              and p.punchTime >= :from
              and p.punchTime <= :to
            order by p.employeeId asc, p.punchTime asc
            """)
    List<RawPunch> findValidInRangeForEmployees(@Param("employeeIds") List<Long> employeeIds,
                                                @Param("from") Instant from,
                                                @Param("to") Instant to);
}
