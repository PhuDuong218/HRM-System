
package com.hrm.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * DTO tiếp nhận yêu cầu cập nhật hồ sơ nhân viên, hỗ trợ kiểm soát xung đột đồng thời (optimistic locking qua version)
 * và theo dõi chính xác những trường nhạy cảm nào được gửi lên (email, CCCD, địa chỉ, SĐT) để cập nhật có chọn lọc.
 */
public class EmployeeUpdateRequestDTO {
    // Các cờ đánh dấu trường dữ liệu có được truyền trong JSON request hay không (phân biệt không gửi với gửi null)
    private boolean emailProvided, identityProvided, addressProvided,phoneProvided;
    /**
     * Kiểm tra payload có gửi kèm số điện thoại để cập nhật hay không.
     */
    public boolean hasPhone(){return phoneProvided;}
    /**
     * Kiểm tra payload có gửi kèm email để cập nhật hay không.
     */
    public boolean hasEmail(){return emailProvided;}
    /**
     * Kiểm tra payload có gửi kèm số CCCD/CMND để cập nhật hay không.
     */
    public boolean hasIdentityNumber(){return identityProvided;}
    /**
     * Kiểm tra payload có gửi kèm địa chỉ để cập nhật hay không.
     */
    public boolean hasAddress(){return addressProvided;}
    /**
     * Xóa bỏ và đặt lại cờ của các thông tin riêng tư (CCCD, địa chỉ) khi người dùng không có quyền sửa các trường này.
     */
    public void ignorePrivateChanges(){identityNumber=null;address=null;identityProvided=false;addressProvided=false;}
    // Mã hash phiên bản hồ sơ (16 ký tự hex) dùng để chống ghi đè dữ liệu cũ khi nhiều người cùng sửa
    @NotBlank(message = "Phải gửi phiên bản hồ sơ đã đọc")
    @Pattern(regexp="[0-9a-fA-F]{16}", message="Phiên bản hồ sơ không hợp lệ")
    private String version;
    public String getVersion(){return version;}
    public void setVersion(String value){version=value;}
    // Giới tính nhân viên (@NotBlank, @Pattern)
    @NotBlank(message="Vui lòng chọn giới tính")
    @Pattern(regexp="MALE|FEMALE|OTHER|UNDISCLOSED",message="Giới tính chưa hợp lệ")
    private String gender;
    public String getGender(){return gender;}
    public void setGender(String value){gender=value;}
    // Lý do chỉnh sửa hồ sơ, bắt buộc nhập để lưu vết audit (@NotBlank, @Size)
    @NotBlank(message="Lý do thay đổi không được để trống")
    @Size(max=1000) private String reason;
    public String getReason(){return reason;}
    public void setReason(String value){reason=value==null?null:value.trim();}

    // Họ tên đầy đủ của nhân viên (@NotBlank, tối đa 200 ký tự)
    @NotBlank(message = "Họ tên không được để trống")
    @Size(max = 200)
    private String fullName;

    // Ngày sinh phải thuộc quá khứ (@Past)
    @Past(message = "Ngày sinh phải trong quá khứ")
    private LocalDate birthDate;

    // Email mới (nếu có gửi lên), kiểm tra đúng định dạng (@Email)
    @Email(message = "Email không hợp lệ")
    @Size(max = 254)
    private String email;

    // Số điện thoại di động Việt Nam 10 chữ số (@Pattern)
    @Pattern(
            regexp = "^0[35789][0-9]{8}$",
            message = "Số điện thoại không hợp lệ"
    )
    private String phone;

    // Số CCCD/CMND gồm 9 hoặc 12 chữ số (@Pattern)
    @Size(max = 50)
    @Pattern(regexp="[0-9]{9}|[0-9]{12}",message="CCCD/CMND phải gồm 9 hoặc 12 chữ số")
    private String identityNumber;

    // Địa chỉ liên hệ/thường trú mới, tối đa 500 ký tự (@Size)
    @Size(max = 500, message = "Địa chỉ không vượt quá 500 ký tự")
    private String address;

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; addressProvided=true; }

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
        emailProvided=true;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
        phoneProvided=true;
    }

    public String getIdentityNumber() {
        return identityNumber;
    }

    public void setIdentityNumber(String identityNumber) {
        this.identityNumber = identityNumber == null ? null : identityNumber.trim();
        identityProvided=true;
    }
}
