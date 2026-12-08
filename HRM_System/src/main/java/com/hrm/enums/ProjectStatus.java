package com.hrm.enums;

/**
 * Enum biểu diễn trạng thái tổng thể theo vòng đời thực hiện của một dự án.
 */
public enum ProjectStatus {
    // Giai đoạn khởi tạo, lập kế hoạch và chuẩn bị nguồn lực
    CHUAN_BI,
    // Dự án đang được triển khai thực hiện
    DANG_THUC_HIEN,
    // Dự án đã nghiệm thu và hoàn thành
    HOAN_THANH
}
