package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.cty.chamcong.domain.entities.Holiday;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HolidayRepository extends JpaRepository<Holiday, Long> {

    Optional<Holiday> findByCompanyIdAndHolidayDate(Long companyId, LocalDate date);

    List<Holiday> findByCompanyIdAndHolidayDateBetween(Long companyId, LocalDate from, LocalDate to);
}
