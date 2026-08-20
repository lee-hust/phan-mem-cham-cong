package vn.cty.chamcong.domain.services.impl;

import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.cty.chamcong.app.dtos.EmployeeDto;
import vn.cty.chamcong.app.dtos.filter.EmployeeParam;
import vn.cty.chamcong.app.response.EmployeeResponse;
import vn.cty.chamcong.app.response.ResponsePage;
import vn.cty.chamcong.config.AppProperties;
import vn.cty.chamcong.config.security.AppUserPrincipal;
import vn.cty.chamcong.config.security.SecurityUtils;
import vn.cty.chamcong.domain.entities.Department;
import vn.cty.chamcong.domain.entities.Employee;
import vn.cty.chamcong.domain.enums.EmploymentStatus;
import vn.cty.chamcong.domain.exceptions.ErrorMessageOm;
import vn.cty.chamcong.domain.exceptions.ExceptionOm;
import vn.cty.chamcong.domain.repositories.DataScopeSpecifications;
import vn.cty.chamcong.domain.repositories.DepartmentRepository;
import vn.cty.chamcong.domain.repositories.EmployeeRepository;
import vn.cty.chamcong.domain.services.EmployeeService;

/**
 * Nghiệp vụ hồ sơ nhân viên.
 *
 * <p>Mọi truy vấn danh sách đều đi qua {@link DataScopeSpecifications} để tự động giới hạn
 * theo phạm vi dữ liệu của người đang đăng nhập — nguyên tắc trong CLAUDE.md mục 4.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmployeeServiceImpl implements EmployeeService {

  private final EmployeeRepository employeeRepository;
  private final DepartmentRepository departmentRepository;
  private final AppProperties properties;

  @Override
  @Transactional(readOnly = true)
  @PreAuthorize("hasAuthority('employee:view')")
  public ResponsePage<Employee, EmployeeResponse> getAllEmployees(
      EmployeeParam employeeParam, Pageable pageable) {
    AppUserPrincipal principal = SecurityUtils.requirePrincipal();

    List<Specification<Employee>> filters = new ArrayList<>();
    filters.add(DataScopeSpecifications.forPrincipal(principal));

    String keyword = employeeParam.getKeyword();
    if (keyword != null && !keyword.isBlank()) {
      filters.add(DataScopeSpecifications.keyword(keyword));
    }
    if (employeeParam.getDepartmentId() != null) {
      filters.add(
          (root, q, cb) -> cb.equal(root.get("departmentId"), employeeParam.getDepartmentId()));
    }
    if (employeeParam.getBranchId() != null) {
      filters.add((root, q, cb) -> cb.equal(root.get("branchId"), employeeParam.getBranchId()));
    }
    if (employeeParam.getActive() != null) {
      filters.add((root, q, cb) -> cb.equal(root.get("active"), employeeParam.getActive()));
    }

    Specification<Employee> spec = filters.get(0);
    for (int i = 1; i < filters.size(); i++) {
      spec = spec.and(filters.get(i));
    }
    Page<Employee> page = employeeRepository.findAll(spec, pageable);
    return new ResponsePage<>(page, EmployeeResponse::from);
  }

  @Override
  @Transactional(readOnly = true)
  @PreAuthorize("hasAuthority('employee:view')")
  public EmployeeResponse getEmployeeById(Long id) {
    Employee employee =
        employeeRepository
            .findById(id)
            .orElseThrow(
                () ->
                    new ExceptionOm(
                        ErrorMessageOm.EMPLOYEE_NOT_FOUND,
                        "Không tìm thấy nhân viên id=" + id));
    assertWithinScope(employee);
    return EmployeeResponse.from(employee);
  }

  @Override
  @Transactional
  @PreAuthorize("hasAuthority('employee:manage')")
  public EmployeeResponse createEmployee(EmployeeDto employeeDto) {
    Long companyId = properties.getDefaultCompanyId();

    if (employeeRepository.existsByEmployeeCodeAndCompanyId(
        employeeDto.getEmployeeCode(), companyId)) {
      throw new ExceptionOm(
          ErrorMessageOm.EMPLOYEE_CODE_DUPLICATED,
          "Mã nhân viên %s đã tồn tại".formatted(employeeDto.getEmployeeCode()));
    }

    Employee employee = new Employee();
    employee.setCompanyId(companyId);
    employee.setEmployeeCode(employeeDto.getEmployeeCode().trim());
    employee.setFullName(employeeDto.getFullName().trim());
    employee.setGender(employeeDto.getGender());
    employee.setDateOfBirth(employeeDto.getDateOfBirth());
    employee.setPhone(employeeDto.getPhone());
    employee.setWorkEmail(employeeDto.getWorkEmail());
    employee.setBranchId(employeeDto.getBranchId());
    employee.setDepartmentId(employeeDto.getDepartmentId());
    employee.setPositionId(employeeDto.getPositionId());
    employee.setDirectManagerId(employeeDto.getDirectManagerId());
    employee.setHireDate(employeeDto.getHireDate());
    employee.setProbationEndDate(employeeDto.getProbationEndDate());
    employee.setDefaultScheduleId(employeeDto.getDefaultScheduleId());
    employee.setAllowMobileCheckin(employeeDto.isAllowMobileCheckin());
    employee.setExemptFromTimekeeping(employeeDto.isExemptFromTimekeeping());
    employee.setEmploymentStatus(
        employeeDto.getProbationEndDate() != null
            ? EmploymentStatus.PROBATION
            : EmploymentStatus.OFFICIAL);

    return EmployeeResponse.from(employeeRepository.save(employee));
  }

  /**
   * Chặn truy cập chéo phạm vi khi lấy chi tiết theo id.
   *
   * <p>Bộ lọc Specification chỉ bảo vệ truy vấn danh sách; nếu quên bước này thì người dùng
   * vẫn có thể đoán id để đọc hồ sơ phòng ban khác.
   */
  private void assertWithinScope(Employee employee) {
    AppUserPrincipal principal = SecurityUtils.requirePrincipal();
    boolean allowed =
        switch (principal.getDataScope()) {
          case ALL -> true;
          case BRANCH ->
              principal.getBranchId() != null
                  && principal.getBranchId().equals(employee.getBranchId());
          case DEPARTMENT ->
              principal.getDepartmentId() != null
                  && principal.getDepartmentId().equals(employee.getDepartmentId());
          case DEPARTMENT_TREE ->
              principal.getDepartmentId() != null
                  && (principal.getDepartmentId().equals(employee.getDepartmentId())
                      || isInSubtree(principal, employee));
          case SELF ->
              principal.getEmployeeId() != null
                  && principal.getEmployeeId().equals(employee.getId());
        };
    if (!allowed) {
      throw new ExceptionOm(ErrorMessageOm.OUT_OF_DATA_SCOPE);
    }
  }

  /**
   * Nhân viên có thuộc nhánh phòng ban cấp dưới của người dùng không.
   *
   * <p>So khớp materialized path: phòng ban của nhân viên nằm trong nhánh nếu {@code tree_path}
   * của nó bắt đầu bằng đường dẫn con của phòng ban người dùng.
   */
  private boolean isInSubtree(AppUserPrincipal principal, Employee employee) {
    String prefix = principal.getDepartmentPath();
    if (prefix == null || prefix.isBlank() || employee.getDepartmentId() == null) {
      return false;
    }
    return departmentRepository
        .findById(employee.getDepartmentId())
        .map(Department::getTreePath)
        .map(path -> path.startsWith(prefix))
        .orElse(false);
  }
}
