package vn.cty.chamcong.domain.repositories;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;
import vn.cty.chamcong.domain.entities.ReportAttendance;
import vn.cty.chamcong.domain.enums.ReportPeriodType;
import vn.cty.chamcong.domain.enums.ReportScopeType;

@Repository
public interface ReportAttendanceRepository
    extends JpaRepository<ReportAttendance, Long>, JpaSpecificationExecutor<ReportAttendance> {

  Optional<ReportAttendance> findByCompanyIdAndScopeTypeAndScopeIdAndPeriodTypeAndPeriodKey(
      Long companyId,
      ReportScopeType scopeType,
      Long scopeId,
      ReportPeriodType periodType,
      String periodKey);

  List<ReportAttendance> findByCompanyIdAndPeriodTypeAndPeriodKeyAndScopeType(
      Long companyId, ReportPeriodType periodType, String periodKey, ReportScopeType scopeType);

  // Không có phương thức xoá chu kỳ ở đây: ReportServiceImpl xoá bằng JDBC ngay trước lệnh ghi,
  // trong cùng một transaction. Thêm bản sao qua @Modifying sẽ tạo ra hai đường xoá cùng dữ liệu
  // mà chỉ một đường được dùng — và bản không dùng sẽ âm thầm lạc hậu.
}
