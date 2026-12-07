package com.hrm.enums;

/**
 * Enum xác định cách thức cấu hình mức tiền phụ cấp trong bảng lương và hợp đồng.
 * Phân biệt giữa khoản phụ cấp cố định bằng tiền mặt và khoản tính theo tỷ lệ phần trăm lương cơ bản.
 */
public enum AllowanceAmountType {
    // Mức phụ cấp cố định theo số tiền cụ thể
    FIXED,
    // Mức phụ cấp tính theo phần trăm (%) trên lương cơ bản
    PERCENT_BASE_SALARY
}
