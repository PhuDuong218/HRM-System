package com.hrm.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * DTO dùng cho API cập nhật từng phần (PATCH) thông tin liên hệ và định danh cá nhân của nhân viên.
 * Hỗ trợ cơ chế kiểm soát xung đột ghi đè dữ liệu (optimistic locking qua trường version)
 * và theo dõi chính xác những trường nào thực sự được client gửi lên thông qua các biến cờ provided.
 */
public class EmployeeContactPatchDTO {
    // Cờ đánh dấu từng trường có xuất hiện trong JSON request hay không (phân biệt "không gửi" với "gửi null")
    private boolean emailProvided, identityProvided, addressProvided;
    /** Kiểm tra xem client có gửi trường email trong yêu cầu PATCH hay không. */
    public boolean hasEmail(){return emailProvided;}
    /** Kiểm tra xem client có gửi trường số CCCD/CMND trong yêu cầu PATCH hay không. */
    public boolean hasIdentityNumber(){return identityProvided;}
    /** Kiểm tra xem client có gửi trường địa chỉ trong yêu cầu PATCH hay không. */
    public boolean hasAddress(){return addressProvided;}
    /** Xóa giá trị và tắt cờ cập nhật đối với thông tin nhạy cảm (CCCD, địa chỉ) khi người dùng không đủ quyền sửa. */
    public void ignorePrivateChanges(){identityNumber=null;address=null;identityProvided=false;addressProvided=false;}
    // Mã phiên bản hồ sơ (chuỗi hex 16 ký tự) dùng để chống ghi đè đồng thời (optimistic locking)
    @jakarta.validation.constraints.NotBlank(message="Phải gửi phiên bản hồ sơ đã đọc")
    @Pattern(regexp="[0-9a-fA-F]{16}",message="Phiên bản hồ sơ không hợp lệ")
    private String version;
    public String getVersion(){return version;}
    public void setVersion(String value){version=value;}
    // Lý do cập nhật thông tin liên hệ (bắt buộc nhập để lưu vết lịch sử thay đổi)
    @jakarta.validation.constraints.NotBlank(message="Lý do thay đổi không được để trống")
    @Size(max=1000) private String reason;
    public String getReason(){return reason;}
    /** Chuẩn hóa lý do bằng cách cắt khoảng trắng đầu/cuối trước khi lưu. */
    public void setReason(String value){reason=value==null?null:value.trim();}

    // Địa chỉ email mới của nhân viên
    @Email(message = "Định dạng email không hợp lệ")
    @Size(max = 254, message = "Email không vượt quá 254 ký tự")
    private String email;

    // Số điện thoại di động Việt Nam (10 chữ số bắt đầu bằng 03, 05, 07, 08, 09) hoặc để trống
    @Pattern(
        regexp = "^(?:0[35789][0-9]{8})?$",
        message = "Số điện thoại phải gồm 10 chữ số hợp lệ hoặc để rỗng"
    )
    private String phone;

    // Địa chỉ liên hệ / thường trú của nhân viên
    @Size(max = 500, message = "Địa chỉ không vượt quá 500 ký tự")
    private String address;

    // Số CMND (9 số) hoặc CCCD (12 số) của nhân viên
    @Size(max = 50, message = "CCCD không vượt quá 50 ký tự")
    @Pattern(regexp="[0-9]{9}|[0-9]{12}",message="CCCD/CMND phải gồm 9 hoặc 12 chữ số")
    private String identityNumber;

    public String getEmail() {
        return email;
    }

    /** Gán giá trị email và bật cờ emailProvided để ghi nhận trường này có được gửi lên. */
    public void setEmail(String email) {
        this.email = email;
        emailProvided=true;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getAddress() {
        return address;
    }

    /** Gán địa chỉ mới và bật cờ addressProvided để ghi nhận trường này có được gửi lên. */
    public void setAddress(String address) {
        this.address = address;
        addressProvided=true;
    }

    public String getIdentityNumber() {
        return identityNumber;
    }

    /** Chuẩn hóa số CCCD/CMND (cắt khoảng trắng) và bật cờ identityProvided khi trường được gửi lên. */
    public void setIdentityNumber(String identityNumber) {
        this.identityNumber = identityNumber == null ? null : identityNumber.trim();
        identityProvided=true;
    }
}
