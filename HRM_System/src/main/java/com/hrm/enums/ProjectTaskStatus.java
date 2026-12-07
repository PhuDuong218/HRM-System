package com.hrm.enums;

/**
 * Enum biểu diễn trạng thái quy trình thực hiện của từng công việc (task) trong dự án.
 */
public enum ProjectTaskStatus {
    // Công việc đã tạo, chờ bắt đầu thực hiện
    CAN_LAM,
    // Công việc đang được thành viên triển khai
    DANG_LAM,
    // Đã hoàn thành phần việc, chờ trưởng dự án kiểm tra/duyệt
    CHO_DUYET,
    // Công việc đã hoàn tất
    HOAN_THANH
}
