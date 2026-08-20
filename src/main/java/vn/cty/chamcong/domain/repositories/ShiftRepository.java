package vn.cty.chamcong.domain.repositories;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.cty.chamcong.domain.entities.Shift;

import java.util.List;
import java.util.Optional;

public interface ShiftRepository extends JpaRepository<Shift, Long> {

    @EntityGraph(attributePaths = "breaks")
    Optional<Shift> findWithBreaksById(Long id);

    @EntityGraph(attributePaths = "breaks")
    List<Shift> findByActiveTrue();

    Optional<Shift> findByCode(String code);
}
