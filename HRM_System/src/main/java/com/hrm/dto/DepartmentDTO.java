package com.hrm.dto;

/**
 * DTO truyền tải thông tin phòng ban giữa các tầng ứng dụng và giao diện client.
 * Bao gồm thông tin cơ bản của phòng ban cùng thông tin trưởng phòng hiện tại (nếu có).
 */
public class DepartmentDTO {
    
    // ID định danh phòng ban
    private Long departmentId;
    // Mã phòng ban duy nhất (VD: IT, HR, ACC...)
    private String departmentCode;
    // Tên đầy đủ của phòng ban
    private String departmentName;
    // Mô tả chức năng, nhiệm vụ của phòng ban
    private String description;
    // Trạng thái hoạt động của phòng ban (true: đang hoạt động, false: ngừng hoạt động)
    private Boolean isActive;
    // ID nhân viên đang giữ chức vụ trưởng phòng
    private Long headEmployeeId;
    // Mã nhân viên của trưởng phòng hiện tại
    private String headEmployeeCode;
    // Họ tên đầy đủ của trưởng phòng hiện tại
    private String headFullName;
    // Ngày bắt đầu có hiệu lực bổ nhiệm trưởng phòng
    private java.time.LocalDate headEffectiveFrom;

    public Long getHeadEmployeeId() { return headEmployeeId; }
    public void setHeadEmployeeId(Long value) { headEmployeeId=value; }
    public String getHeadEmployeeCode() { return headEmployeeCode; }
    public void setHeadEmployeeCode(String value) { headEmployeeCode=value; }
    public String getHeadFullName() { return headFullName; }
    public void setHeadFullName(String value) { headFullName=value; }
    public java.time.LocalDate getHeadEffectiveFrom() { return headEffectiveFrom; }
    public void setHeadEffectiveFrom(java.time.LocalDate value) { headEffectiveFrom=value; }

    // --- GETTERS & SETTERS ---
    // (Sử dụng Generate Getters and Setters của VS Code cho 5 biến này)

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
