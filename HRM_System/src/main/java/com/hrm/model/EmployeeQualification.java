package com.hrm.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Entity lưu thông tin bằng cấp, chứng chỉ và trình độ chuyên môn của nhân viên (kế thừa BaseEntity).
 * Annotation @Entity đánh dấu thực thể JPA và @Table(name = "employee_qualifications") ánh xạ tới bảng employee_qualifications.
 */
@Entity
@Table(name = "employee_qualifications")
public class EmployeeQualification extends BaseEntity {

    // Khóa chính tự tăng (@Id, GenerationType.IDENTITY) của bản ghi bằng cấp.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "employee_qualification_id")
    private Long employeeQualificationId;

    // Nhân viên sở hữu bằng cấp/chứng chỉ (@ManyToOne LAZY; @JoinColumn employee_id bắt buộc).
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    // Bậc trình độ chuyên môn (@ManyToOne LAZY; @JoinColumn qualification_level_id bắt buộc).
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "qualification_level_id", nullable = false)
    private QualificationLevel qualificationLevel;

    // Chuyên ngành đào tạo.
    @Column(name = "major", length = 200)
    private String major;

    // Tên trường hoặc cơ sở đào tạo cấp bằng/chứng chỉ.
    @Column(name = "institution", length = 300)
    private String institution;

    // Năm tốt nghiệp hoặc năm được cấp chứng chỉ.
    @Column(name = "graduation_year")
    private Integer graduationYear;

    // Số hiệu văn bằng hoặc chứng chỉ.
    @Column(name = "certificate_number", length = 100)
    private String certificateNumber;

    // Cờ đánh dấu bằng cấp chính dùng đại diện trình độ của nhân viên.
    @Column(name = "is_primary", nullable = false)
    private Boolean isPrimary = false;

    // Lưu trạng thái xóa mềm; không xóa vật lý bản ghi.
    @Column(name = "is_deleted", nullable = false)
    private Boolean isDeleted = false;

    // Thời điểm thực hiện xóa mềm bản ghi.
    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    // ID người dùng thực hiện xóa mềm bản ghi.
    @Column(name = "deleted_by")
    private Long deletedBy;
    public Long getEmployeeQualificationId() { return employeeQualificationId; }
    public void setEmployeeQualificationId(Long value) { this.employeeQualificationId = value; }
    public Employee getEmployee() { return employee; }
    public void setEmployee(Employee value) { this.employee = value; }
    public QualificationLevel getQualificationLevel() { return qualificationLevel; }
    public void setQualificationLevel(QualificationLevel value) { this.qualificationLevel = value; }
    public String getMajor() { return major; }
    public void setMajor(String value) { this.major = value; }
    public String getInstitution() { return institution; }
    public void setInstitution(String value) { this.institution = value; }
    public Integer getGraduationYear() { return graduationYear; }
    public void setGraduationYear(Integer value) { this.graduationYear = value; }
    public String getCertificateNumber() { return certificateNumber; }
    public void setCertificateNumber(String value) { this.certificateNumber = value; }
    public Boolean getIsPrimary() { return isPrimary; }
    public void setIsPrimary(Boolean value) { this.isPrimary = value; }
    public Boolean getIsDeleted() { return isDeleted; }
    public void setIsDeleted(Boolean value) { this.isDeleted = value; }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public void setDeletedAt(LocalDateTime value) { this.deletedAt = value; }
    public Long getDeletedBy() { return deletedBy; }
    public void setDeletedBy(Long value) { this.deletedBy = value; }
}
