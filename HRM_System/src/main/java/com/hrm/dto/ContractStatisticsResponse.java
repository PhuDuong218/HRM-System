package com.hrm.dto;

import java.time.LocalDate;

/**
 * DTO (Record) trả về kết quả thống kê hợp đồng lao động phục vụ màn hình báo cáo và dashboard HR.
 * Chứa các tham số lọc báo cáo và số lượng hợp đồng theo từng trạng thái nghiệp vụ.
 */
public record ContractStatisticsResponse(
        // Ngày bắt đầu khoảng thời gian thống kê
        LocalDate fromDate,
        // Ngày kết thúc khoảng thời gian thống kê
        LocalDate toDate,
        // Ngày mốc lập báo cáo để tính hợp đồng đang hiệu lực hoặc sắp hết hạn
        LocalDate reportDate,
        // ID phòng ban được lọc (null nếu thống kê toàn công ty)
        Long departmentId,
        // Ngưỡng số ngày dùng để cảnh báo hợp đồng sắp hết hạn (ví dụ: 30 ngày tới)
        int expiringWithinDays,
        // Tổng số hợp đồng thỏa điều kiện lọc
        long contractCount,
        // Số hợp đồng đang có hiệu lực tại ngày báo cáo
        long effectiveCount,
        // Số hợp đồng sắp hết hạn trong khoảng expiringWithinDays ngày tới
        long expiringCount) {
}
