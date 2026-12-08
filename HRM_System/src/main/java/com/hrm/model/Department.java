package com.hrm.model;

// import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
// import jakarta.persistence.Version;

/**
 * Thực thể ánh xạ bảng phòng ban ({@code departments}) trong cơ cấu tổ chức của hệ thống HRM.
 * Sử dụng {@code @Entity} và {@code @Table} để ánh xạ ORM, đồng thời kế thừa {@link BaseEntity} để lưu thông tin audit và phiên bản dữ liệu.
 */
@Entity
@Table(name = "departments")
public class Department extends BaseEntity { // Kế thừa toàn bộ cột từ BaseEntity

    // Khóa chính tự tăng (IDENTITY) định danh phòng ban
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "department_id")
    private Long departmentId;

    // Mã phòng ban duy nhất trong hệ thống (không trùng lặp, tối đa 50 ký tự)
    @Column(name = "department_code", unique = true, nullable = false, length = 50)
    private String departmentCode;

    // Tên phòng ban
    @Column(name = "department_name", nullable = false, length = 200)
    private String departmentName;

    // Mô tả chức năng, nhiệm vụ của phòng ban
    @Column(name = "description", length = 1000)
    private String description;

    // Trạng thái hoạt động của phòng ban (đang hoạt động hoặc đã ngừng)
    @Column(name = "is_active", nullable = false)
    private Boolean isActive;

    // --- CONSTRUCTORS ---
    public Department() {
    }

    // public Department(String departmentCode, String departmentName, String description, Boolean isActive, LocalDateTime createdAt, LocalDateTime updatedAt, Long createdBy, Long updatedBy) {
    //     this.departmentCode = departmentCode;
    //     this.departmentName = departmentName;
    //     this.description = description;
    //     this.isActive = isActive;
    //     this.createdAt = createdAt;
    //     this.updatedAt = updatedAt;
    //     this.createdBy = createdBy;
    //     this.updatedBy = updatedBy;
    // }

    public Long getDepartmentId() {
        return departmentId;
    }

    public void setDepartmentId(Long departmentId) {
        this.departmentId = departmentId;
    }

    public String getDepartmentCode() {
        return departmentCode;
    }

    public void setDepartmentCode(String departmentCode) {
        this.departmentCode = departmentCode;
    }

    public String getDepartmentName() {
    return departmentName;
}

    public void setDepartmentName(String departmentName) {
        this.departmentName = departmentName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }

}
