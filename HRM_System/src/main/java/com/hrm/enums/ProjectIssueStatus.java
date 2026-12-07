package com.hrm.enums;

/**
 * Enum biểu diễn trạng thái xử lý vấn đề hoặc rủi ro trong dự án.
 */
public enum ProjectIssueStatus {
    // Vấn đề mới được ghi nhận, chưa xử lý
    MO,
    // Đang trong quá trình khắc phục, xử lý
    DANG_XU_LY,
    // Đã xử lý xong và đóng vấn đề
    DA_GIAI_QUYET
}
