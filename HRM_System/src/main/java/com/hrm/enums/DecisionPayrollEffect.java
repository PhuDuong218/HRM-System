package com.hrm.enums;

/**
 * Enum xác định tác động tài chính của quyết định nhân sự lên bảng lương hàng tháng.
 * Các giá trị: NONE (không ảnh hưởng đến lương), ADD (cộng thêm vào thu nhập), DEDUCT (khấu trừ vào lương).
 */
public enum DecisionPayrollEffect {
    // NONE: Không tác động lương | ADD: Cộng thêm vào lương | DEDUCT: Khấu trừ lương
    NONE, ADD, DEDUCT
}