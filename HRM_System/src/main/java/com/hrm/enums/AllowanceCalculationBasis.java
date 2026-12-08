package com.hrm.enums;

/**
 * Enum quy định căn cứ tính toán phụ cấp thực nhận cho nhân viên trong kỳ lương.
 * Các giá trị: THEO_KY (trọn gói theo kỳ lương), THEO_NGAY_CONG (tỷ lệ theo số ngày công thực tế), THEO_GIO (tính theo số giờ làm việc).
 */
public enum AllowanceCalculationBasis { THEO_KY, THEO_NGAY_CONG, THEO_GIO }