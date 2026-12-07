package com.hrm.dto;

/**
 * DTO trả về thông tin chức vụ/vị trí công việc trong danh mục tổ chức nhân sự của hệ thống HRM.
 * Chứa mã chức vụ, tên chức vụ, mô tả công việc và trạng thái đang sử dụng.
 */
// Du lieu API tra ve cho client
public class PositionDTO {

    // ID định danh duy nhất của chức vụ
    private Long positionId;
    // Mã chức vụ chuẩn hóa (ví dụ: DEV, HR_MGR)
    private String positionCode;
    // Tên hiển thị của chức vụ
    private String positionName;
    // Mô tả ngắn gọn về vai trò/trách nhiệm của chức vụ
    private String description;
    // Trạng thái hoạt động của chức vụ (true: đang dùng, false: ngừng sử dụng)
    private Boolean isActive;

    public Long getPositionId() {
        return positionId;
    }

    public void setPositionId(Long positionId) {
        this.positionId = positionId;
    }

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
