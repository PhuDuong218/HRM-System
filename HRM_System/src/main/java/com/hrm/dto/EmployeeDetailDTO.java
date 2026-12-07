package com.hrm.dto;

import java.time.LocalDate;

/**
 * DTO biểu diễn hồ sơ chi tiết của nhân viên, kế thừa các thông tin cơ bản từ EmployeeDTO.
 * Bổ sung thêm các thông tin nhạy cảm/riêng tư (địa chỉ, số CCCD/CMND) và ngày nghỉ việc (nếu có)
 * để trả về cho màn hình xem chi tiết hồ sơ nhân sự.
 */
public class EmployeeDetailDTO extends EmployeeDTO {

    // Địa chỉ liên hệ / cư trú của nhân viên
    private String address;
    // Số CMND hoặc CCCD
    private String identityNumber;
    // Ngày nghỉ việc / chấm dứt hợp đồng lao động (null nếu đang làm việc)
    private LocalDate terminationDate;

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getIdentityNumber() {
        return identityNumber;
    }

    public void setIdentityNumber(String identityNumber) {
        this.identityNumber = identityNumber;
    }

    public LocalDate getTerminationDate() {
        return terminationDate;
    }

    public void setTerminationDate(LocalDate terminationDate) {
        this.terminationDate = terminationDate;
    }
}