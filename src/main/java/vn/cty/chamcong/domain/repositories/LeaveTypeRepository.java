package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.cty.chamcong.domain.entities.LeaveType;

import java.util.List;
import java.util.Optional;

public interface LeaveTypeRepository extends JpaRepository<LeaveType, Long> {

    Optional<LeaveType> findByCode(String code);

    List<LeaveType> findByActiveTrue();
}
