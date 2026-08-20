package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.cty.chamcong.domain.entities.Roster;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface RosterRepository extends JpaRepository<Roster, Long> {

    Optional<Roster> findByEmployeeIdAndWorkDate(Long employeeId, LocalDate workDate);

    List<Roster> findByEmployeeIdAndWorkDateBetween(Long employeeId, LocalDate from, LocalDate to);

    List<Roster> findByWorkDateBetweenAndEmployeeIdIn(LocalDate from, LocalDate to,
                                                      List<Long> employeeIds);
}
