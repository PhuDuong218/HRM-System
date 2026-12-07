package com.hrm.enums;

/**
 * Enum biểu diễn trạng thái phê duyệt các khoản chi phí phát sinh trong dự án.
 */
public enum ProjectExpenseStatus {
    // Đang chờ quản lý xem xét phê duyệt
    CHO_DUYET,
    // Đã được phê duyệt chi phí
    DA_DUYET,
    // Bị từ chối phê duyệt
    TU_CHOI
}
