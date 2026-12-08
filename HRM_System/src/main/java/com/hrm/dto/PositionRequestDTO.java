package com.hrm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * DTO tiếp nhận dữ liệu đầu vào từ client khi thêm mới hoặc cập nhật thông tin chức vụ.
 * Áp dụng Jakarta Validation (@NotBlank, @Size) để kiểm tra hợp lệ dữ liệu trước khi lưu xuống database.
 */
// Du lieu client gui len khi them / sua chuc vu
public class PositionRequestDTO {

    // @NotBlank: bắt buộc nhập mã chức vụ; @Size: giới hạn tối đa 50 ký tự
    @NotBlank(message = "Ma chuc vu khong duoc de trong")
    @Size(max = 50, message = "Ma chuc vu khong duoc qua 50 ky tu")
    private String positionCode;

    // @NotBlank: bắt buộc nhập tên chức vụ; @Size: giới hạn tối đa 200 ký tự
    @NotBlank(message = "Ten chuc vu khong duoc de trong")
    @Size(max = 200, message = "Ten chuc vu khong duoc qua 200 ky tu")
    private String positionName;

    // @Size: mô tả chức vụ không bắt buộc, giới hạn tối đa 1000 ký tự
    @Size(max = 1000, message = "Mo ta khong duoc qua 1000 ky tu")
    private String description;

    // Them moi: he thong mac dinh true. Cap nhat: gui true/false de thay doi.
    private Boolean isActive;

    public String getPositionCode() {
        return positionCode;
    }

    public void setPositionCode(String positionCode) {
        this.positionCode = positionCode;
    }

    public String getPositionName() {
        return positionName;
    }

    public void setPositionName(String positionName) {
        this.positionName = positionName;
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
