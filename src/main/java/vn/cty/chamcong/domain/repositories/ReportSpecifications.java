package vn.cty.chamcong.domain.repositories;

import jakarta.persistence.criteria.Predicate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/**
 * Bộ lọc động cho các bảng báo cáo và nhật ký job.
 *
 * <p><b>Vì sao không dùng {@code @Query} với mẫu {@code (:param IS NULL OR field = :param)}.</b>
 * Mẫu đó rất phổ biến nhưng vỡ với tham số kiểu enum trên Hibernate 6: ở vế {@code IS NULL},
 * Hibernate không có gì để suy ra kiểu của tham số, nên câu truy vấn qua được bước kiểm tra lúc
 * khởi động rồi mới ném lỗi lúc chạy. Lỗi kiểu đó tệ gấp đôi — ứng dụng lên bình thường và chỉ
 * gãy khi người dùng bấm vào đúng màn hình đó.
 *
 * <p>Với Specification, điều kiện nào null thì đơn giản là không được thêm vào danh sách, nên
 * không bao giờ tồn tại phép so sánh mà Hibernate phải đoán kiểu.
 *
 * <p>Các phương thức dùng tên thuộc tính dạng chuỗi để một bộ lọc phục vụ được cả
 * {@code ReportAttendance} lẫn {@code ReportPayroll} — hai bảng không có lớp cha chung nhưng
 * trùng nhau ở toàn bộ trường lọc. Cách này giống {@link DataScopeSpecifications} đang dùng.
 */
public final class ReportSpecifications {

  private ReportSpecifications() {}

  /** Bộ lọc chung cho hai bảng báo cáo. Tham số nào null thì bỏ qua điều kiện đó. */
  public static <T> Specification<T> report(
      Long companyId,
      Enum<?> scopeType,
      Enum<?> periodType,
      String periodKey,
      Long departmentId,
      String keyword) {

    return (root, query, cb) -> {
      List<Predicate> predicates = new ArrayList<>();
      predicates.add(cb.equal(root.get("companyId"), companyId));

      if (scopeType != null) {
        predicates.add(cb.equal(root.get("scopeType"), scopeType));
      }
      if (periodType != null) {
        predicates.add(cb.equal(root.get("periodType"), periodType));
      }
      if (periodKey != null && !periodKey.isBlank()) {
        predicates.add(cb.equal(root.get("periodKey"), periodKey));
      }
      if (departmentId != null) {
        predicates.add(cb.equal(root.get("departmentId"), departmentId));
      }
      if (keyword != null && !keyword.isBlank()) {
        predicates.add(
            cb.like(cb.lower(root.get("scopeName")), "%" + keyword.toLowerCase().trim() + "%"));
      }
      return cb.and(predicates.toArray(new Predicate[0]));
    };
  }

  /** Bộ lọc nhật ký chạy job. */
  public static <T> Specification<T> jobExecution(
      String jobName, Enum<?> status, OffsetDateTime from, OffsetDateTime to) {

    return (root, query, cb) -> {
      List<Predicate> predicates = new ArrayList<>();

      if (jobName != null && !jobName.isBlank()) {
        predicates.add(cb.equal(root.get("jobName"), jobName));
      }
      if (status != null) {
        predicates.add(cb.equal(root.get("status"), status));
      }
      if (from != null) {
        predicates.add(cb.greaterThanOrEqualTo(root.get("startedAt"), from));
      }
      if (to != null) {
        predicates.add(cb.lessThanOrEqualTo(root.get("startedAt"), to));
      }
      // Không có điều kiện nào thì trả về mệnh đề luôn đúng, tránh cb.and() rỗng
      return predicates.isEmpty()
          ? cb.conjunction()
          : cb.and(predicates.toArray(new Predicate[0]));
    };
  }
}
