package com.hrm.dto;

import java.time.LocalDate;

/**
 * DTO đại diện cho thông tin tóm tắt của nhân viên khi trả dữ liệu danh sách ra API.
 * Gom phẳng (flatten) cả thông tin cá nhân lẫn thông tin phòng ban, chức vụ hiện tại
 * để Front-end hiển thị trực tiếp lên bảng mà không cần lồng nhiều đối tượng.
 */
public class EmployeeDTO {
    // Mã phiên bản hồ sơ phục vụ kiểm soát xung đột khi cập nhật đồng thời (optimistic locking)
    private String version;
    public String getVersion() { return version; }
    public void setVersion(String value) { version = value; }
    // Giới tính của nhân viên
    private String gender;
    public String getGender(){return gender;}
    public void setGender(String value){gender=value;}

    // --- THÔNG TIN CÁ NHÂN CƠ BẢN ---
    private Long employeeId;
    private String employeeCode;
    private String fullName;
    private LocalDate birthDate;
    private String email;
    private String phone;
    // Ngày chính thức vào làm việc tại công ty
    private LocalDate hireDate;
    private String employmentStatus; // DANG_LAM hoặc DA_NGHI

    // --- THÔNG TIN CÔNG TÁC HIỆN TẠI (Lấy từ bảng employee_assignments) ---
    // Thiết kế phẳng (Flatten) để Front-end dễ hiển thị trên Table
    private Long currentDepartmentId;
    private String currentDepartmentName;
    // Tên phòng ban trước đó (dùng để tham chiếu khi nhân viên vừa được điều chuyển)
    private String previousDepartmentName;

    public String getPreviousDepartmentName() { return previousDepartmentName; }
    public void setPreviousDepartmentName(String name) { previousDepartmentName = name; }
    // ID và tên chức vụ hiện tại của nhân viên
    private Long currentPositionId;
    private String currentPositionName;

    public Long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Long employeeId) {
        this.employeeId = employeeId;
    }

    public String getEmployeeCode() {
        return employeeCode;
    }

    public void setEmployeeCode(String employeeCode) {
        this.employeeCode = employeeCode;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }

    public void setBirthDate(LocalDate birthDate) {
        this.birthDate = birthDate;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public LocalDate getHireDate() {
        return hireDate;
    }

    public void setHireDate(LocalDate hireDate) {
        this.hireDate = hireDate;
    }

    public String getEmploymentStatus() {
        return employmentStatus;
    }

    public void setEmploymentStatus(String employmentStatus) {
        this.employmentStatus = employmentStatus;
    }

    public Long getCurrentDepartmentId() {
        return currentDepartmentId;
    }

    public void setCurrentDepartmentId(Long currentDepartmentId) {
        this.currentDepartmentId = currentDepartmentId;
    }

    public String getCurrentDepartmentName() {
        return currentDepartmentName;
    }

    public void setCurrentDepartmentName(String currentDepartmentName) {
        this.currentDepartmentName = currentDepartmentName;
    }

    public Long getCurrentPositionId() {
        return currentPositionId;
    }

    public void setCurrentPositionId(Long currentPositionId) {
        this.currentPositionId = currentPositionId;
    }

    public String getCurrentPositionName() {
        return currentPositionName;
    }

    public void setCurrentPositionName(String currentPositionName) {
        this.currentPositionName = currentPositionName;
    }

}
