package com.hrm.repository.projection;

/**
 * Interface Projection biểu diễn một khoảng thời gian tăng ca (OT) thực tế đã được xác nhận.
 * Kế thừa {@link WorkIntervalRow} (chứa thời điểm bắt đầu và kết thúc) và bổ sung thời gian nghỉ giữa ca OT.
 */
public interface OvertimeIntervalRow extends WorkIntervalRow {

    /**
     * Chức năng: Lấy tổng số phút nghỉ giải lao thực tế trong khoảng tăng ca để trừ khi tính giờ OT.
     * Kết quả: Số phút nghỉ giữa ca ({@link Integer}).
     */
    Integer getBreakMinutes();
}
