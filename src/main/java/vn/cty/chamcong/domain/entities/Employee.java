package vn.cty.chamcong.domain.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import vn.cty.chamcong.domain.enums.EmployeeType;
import vn.cty.chamcong.domain.enums.EmploymentStatus;

/** Hồ sơ nhân viên. */
@Entity
@Table(name = "employee", schema = "org")
@Getter
@Setter
@NoArgsConstructor
public class Employee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "employee_code", nullable = false, length = 30)
    private String employeeCode;

    @Column(name = "full_name", nullable = false, length = 255)
    private String fullName;

    @Column(length = 10)
    private String gender;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "national_id", length = 20)
    private String nationalId;

    @Column(length = 20)
    private String phone;

    @Column(name = "work_email", length = 150)
    private String workEmail;

    @Column(name = "personal_email", length = 150)
    private String personalEmail;

    @Column(name = "current_address", length = 500)
    private String currentAddress;

    @Column(name = "branch_id")
    private Long branchId;

    @Column(name = "department_id")
    private Long departmentId;

    @Column(name = "position_id")
    private Long positionId;

    @Column(name = "direct_manager_id")
    private Long directManagerId;

    @Column(name = "hire_date", nullable = false)
    private LocalDate hireDate;

    @Column(name = "probation_end_date")
    private LocalDate probationEndDate;

    @Column(name = "official_date")
    private LocalDate officialDate;

    @Column(name = "resign_date")
    private LocalDate resignDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_status", nullable = false, length = 20)
    private EmploymentStatus employmentStatus = EmploymentStatus.PROBATION;

    @Enumerated(EnumType.STRING)
    @Column(name = "employee_type", nullable = false, length = 20)
    private EmployeeType employeeType = EmployeeType.FULLTIME;

    @Column(name = "avatar_url", length = 500)
    private String avatarUrl;

    @Column(name = "tax_code", length = 20)
    private String taxCode;

    @Column(name = "social_insurance_no", length = 20)
    private String socialInsuranceNo;

    @Column(name = "bank_account_no", length = 30)
    private String bankAccountNo;

    @Column(name = "bank_name", length = 150)
    private String bankName;

    @Column(name = "default_schedule_id")
    private Long defaultScheduleId;

    /** Không tính công theo giờ, VD quản lý cấp cao hoặc nhân viên thị trường. */
    @Column(name = "exempt_from_timekeeping", nullable = false)
    private boolean exemptFromTimekeeping;

    @Column(name = "allow_mobile_checkin", nullable = false)
    private boolean allowMobileCheckin;

    @Column(length = 1000)
    private String note;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    @Column(name = "updated_by")
    private Long updatedBy;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    /** Nhân viên còn đang làm việc tại một ngày cụ thể. */
    public boolean isEmployedOn(LocalDate date) {
        if (date.isBefore(hireDate)) {
            return false;
        }
        return resignDate == null || !date.isAfter(resignDate);
    }
}
