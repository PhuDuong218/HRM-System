
package com.hrm.repository.projection;

import java.math.BigDecimal;

/**
 * Projection ánh xạ dòng kết quả thống kê tổng hợp ngày công, nghỉ phép và tăng ca từ native SQL.
 * Dùng cho {@code WorkStatisticsRepository} khi tổng hợp số liệu báo cáo chấm công theo khoảng thời gian.
 */
public interface WorkStatisticsRow {

    /**
     * Lấy tổng số ngày đi làm đã được xác nhận.
     */
    Long getConfirmedWorkDays();

    /**
     * Lấy tổng số ngày vắng mặt đã được xác nhận.
     */
    Long getConfirmedAbsentDays();

    /**
     * Lấy tổng số đơn xin nghỉ phép đã được phê duyệt.
     */
    Long getApprovedLeaveRequests();

    /**
     * Lấy tổng số giờ nghỉ phép đã được phê duyệt.
     */
    BigDecimal getApprovedLeaveHours();

    /**
     * Lấy tổng số đơn tăng ca (OT) đã được phê duyệt và xác nhận.
     */
    Long getApprovedOvertimeRequests();

    /**
     * Lấy tổng số giờ tăng ca (OT) đã được phê duyệt và xác nhận.
     */
    BigDecimal getApprovedOvertimeHours();
}
