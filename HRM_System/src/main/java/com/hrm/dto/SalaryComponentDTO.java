package com.hrm.dto;

import com.hrm.enums.SalaryComponentDirection;

/**
 * DTO trả về thông tin Thành phần lương (phụ cấp, thưởng, khấu trừ...) trong hệ thống tính lương.
 * Chứa mã, tên thành phần, chiều tác động (cộng/trừ) và trạng thái sử dụng.
 */
public class SalaryComponentDTO {
    // ID định danh thành phần lương
    private Long componentId;
    // Mã thành phần lương duy nhất
    private String componentCode;
    // Tên hiển thị của thành phần lương
    private String componentName;
    // Chiều tính lương: cộng thêm (ADD) hoặc khấu trừ (DEDUCT)
    private SalaryComponentDirection direction;
    // Trạng thái đang kích hoạt hay tạm ngưng
    private Boolean isActive;

    /**
     * Constructor mặc định phục vụ quá trình ánh xạ/deserialization của Jackson và các framework.
     */
    public SalaryComponentDTO() {}

    /**
     * Constructor khởi tạo đầy đủ thông tin thành phần lương từ dữ liệu truy vấn.
     */
    public SalaryComponentDTO(Long componentId, String componentCode, String componentName, SalaryComponentDirection direction, Boolean isActive) {
        this.componentId = componentId;
        this.componentCode = componentCode;
        this.componentName = componentName;
        this.direction = direction;
        this.isActive = isActive;
    }

    public Long getComponentId() { return componentId; }
    public void setComponentId(Long componentId) { this.componentId = componentId; }

    public String getComponentCode() { return componentCode; }
    public void setComponentCode(String componentCode) { this.componentCode = componentCode; }

    public String getComponentName() { return componentName; }
    public void setComponentName(String componentName) { this.componentName = componentName; }

    public SalaryComponentDirection getDirection() { return direction; }
    public void setDirection(SalaryComponentDirection direction) { this.direction = direction; }

    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }
}