package com.hrm.enums;

/**
 * Enum biểu diễn mức độ nghiêm trọng của rủi ro hoặc vấn đề phát sinh trong dự án.
 */
public enum ProjectIssueSeverity {
    // Mức độ ảnh hưởng thấp
    THAP,
    // Mức độ ảnh hưởng trung bình
    TRUNG_BINH,
    // Mức độ ảnh hưởng cao, cần ưu tiên xử lý
    CAO,
    // Mức độ nghiêm trọng, ảnh hưởng trực tiếp tới tiến độ hoặc chất lượng dự án
    NGHIEM_TRONG
}
