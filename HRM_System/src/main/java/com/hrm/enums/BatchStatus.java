package com.hrm.enums;

/**
 * Enum biểu diễn trạng thái vòng đời của một kỳ tính lương (Payroll Batch) trong hệ thống.
 * Kiểm soát quyền chỉnh sửa, chốt số liệu và phát hành phiếu lương cho nhân viên.
 */
public enum BatchStatus {
    NHAP,       // Bản nháp đang tính toán, có thể chỉnh sửa
    DA_CHOT,       // Đã chốt số liệu, khóa cứng dữ liệu
    CONG_BO     // Đã công bố để phát hành phiếu lương cho nhân viên
}