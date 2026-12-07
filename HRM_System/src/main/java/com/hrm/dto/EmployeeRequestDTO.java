package com.hrm.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * DTO tiếp nhận thông tin đầu vào khi tạo mới hồ sơ nhân viên trong hệ thống HRM.
 * Áp dụng Bean Validation (@NotBlank, @NotNull, @Pattern, @Email, @Past, @Positive) cho thông tin cá nhân và phân công công tác ban đầu.
 */
public class EmployeeRequestDTO {
    // Giới tính nhân viên, bắt buộc khớp một trong các giá trị quy định (@NotBlank, @Pattern)
    @NotBlank(message="Vui lòng chọn giới tính")
    @Pattern(regexp="MALE|FEMALE|OTHER|UNDISCLOSED",message="Giới tính chưa hợp lệ")
    private String gender;
    public String getGender(){return gender;}
    public void setGender(String value){gender=value;}

    // Mã nhân viên (tùy chọn hoặc tự sinh), giới hạn tối đa 50 ký tự (@Size)
    @Size(max = 50, message = "Mã nhân viên không vượt quá 50 ký tự")
    private String employeeCode;

    // Họ và tên đầy đủ của nhân viên, bắt buộc nhập (@NotBlank)
    @NotBlank(message = "Họ và tên không được để trống")
    @Size(max = 200, message = "Họ và tên không vượt quá 200 ký tự")
    private String fullName;

    // Ngày sinh phải là ngày trong quá khứ (@Past)
    @Past(message = "Ngày sinh phải là một ngày trong quá khứ")
    private LocalDate birthDate;

    // Địa chỉ email công việc/cá nhân, kiểm tra bắt buộc và đúng định dạng (@NotBlank, @Email)
    @NotBlank(message = "Email không được để trống")
    @Email(message = "Định dạng email không hợp lệ")
    @Size(max = 254)
    private String email;

    // Số điện thoại di động Việt Nam gồm 10 chữ số bắt đầu bằng 03/05/07/08/09 (@Pattern)
    @Pattern(
    regexp = "^0[35789][0-9]{8}$",
    message = "Số điện thoại phải gồm 10 chữ số hợp lệ"
)
    private String phone;

    // Ngày chính thức bắt đầu làm việc, bắt buộc nhập (@NotNull)
    @NotNull(message = "Ngày bắt đầu làm việc không được để trống")
    private LocalDate hireDate;

    // Số CMND/CCCD (9 hoặc 12 chữ số), bắt buộc nhập (@NotBlank, @Pattern)
    @Size(max = 50)
    @NotBlank(message = "CCCD/CMND không được để trống")
    @Pattern(regexp = "[0-9]{9}|[0-9]{12}", message = "CCCD/CMND phải gồm 9 hoặc 12 chữ số")
    private String identityNumber; // Căn cước công dân

    // --- CÁC TRƯỜNG BẮT BUỘC ĐỂ TẠO PHÂN CÔNG CÔNG TÁC ---
    
    // ID phòng ban tiếp nhận nhân viên mới (@NotNull, @Positive)
    @NotNull(message = "Bắt buộc phải chọn Phòng ban khi thêm nhân viên")
    @jakarta.validation.constraints.Positive(message = "ID phòng ban phải lớn hơn 0")
    private Long departmentId;

    // ID chức vụ được bổ nhiệm ban đầu (@NotNull, @Positive)
    @NotNull(message = "Bắt buộc phải chọn Chức vụ khi thêm nhân viên")
    @jakarta.validation.constraints.Positive(message = "ID chức vụ phải lớn hơn 0")
    private Long positionId;
// Địa chỉ thường trú/liên hệ của nhân viên, bắt buộc nhập (@NotBlank, @Size)
@NotBlank(message = "Địa chỉ không được để trống")
@Size(max = 500, message = "Địa chỉ không vượt quá 500 ký tự")
private String address;
    // TODO: Sử dụng Generate Getters and Setters cho toàn bộ các biến trên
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

    public String getIdentityNumber() {
        return identityNumber;
    }

    public void setIdentityNumber(String identityNumber) {
        this.identityNumber = identityNumber == null ? null : identityNumber.trim();
    }

    public Long getDepartmentId() {
        return departmentId;
    }

    public void setDepartmentId(Long departmentId) {
        this.departmentId = departmentId;
    }

    public Long getPositionId() {
        return positionId;
    }

    public void setPositionId(Long positionId) {
        this.positionId = positionId;
    }

    public String getAddress() {
    return address;
}

public void setAddress(String address) {
    this.address = address;
}

}
