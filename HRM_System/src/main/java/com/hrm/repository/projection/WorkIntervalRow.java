package com.hrm.repository.projection;

import java.time.LocalDateTime;

/**
 * Projection ánh xạ một khoảng thời gian làm việc, nghỉ phép hoặc tăng ca từ truy vấn native SQL.
 * Được sử dụng trong {@code WorkStatisticsRepository} để tính toán trùng lắp và tổng hợp giờ công.
 */
public interface WorkIntervalRow {

    /**
     * Lấy thời điểm bắt đầu của khoảng thời gian (ví dụ: thời gian bắt đầu nghỉ phép hoặc tăng ca).
     */
    LocalDateTime getStartsAt();

    /**
     * Lấy thời điểm kết thúc của khoảng thời gian (ví dụ: thời gian kết thúc nghỉ phép hoặc tăng ca).
     */
    LocalDateTime getEndsAt();
}
