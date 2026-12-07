package com.hrm.enums;

/**
 * Enum biểu diễn trạng thái công tác hiện tại của nhân viên trong hệ thống HRM.
 * Dùng để lọc nhân sự đang hoạt động khi phân ca, chấm công và tính lương.
 */
public enum EmploymentStatus {
    // Nhân viên đang làm việc tại công ty
    DANG_LAM,
    // Nhân viên đã nghỉ việc / ngừng công tác
    DA_NGHI
}