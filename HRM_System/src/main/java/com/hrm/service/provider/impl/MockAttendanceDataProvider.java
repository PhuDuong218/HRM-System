package com.hrm.service.provider.impl;

import com.hrm.dto.AttendanceSummaryDTO;
import com.hrm.service.provider.AttendanceDataProvider;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Lớp cài đặt giả lập (Mock) của {@link AttendanceDataProvider}, trả về số liệu chấm công mẫu cố định phục vụ kiểm thử và demo.
 * Annotation {@code @Service} đăng ký bean tầng nghiệp vụ trong Spring Container để có thể inject khi chạy chế độ mô phỏng.
 */
@Service
public class MockAttendanceDataProvider implements AttendanceDataProvider {
    /**
     * Chức năng: Báo hiệu đây là nguồn dữ liệu chấm công giả lập.
     * Đầu vào: Annotation {@code @Override} ghi đè phương thức mặc định từ {@link AttendanceDataProvider}.
     * Xử lý & Kết quả: Trả về {@code true}.
     */
    @Override public boolean isSynthetic() { return true; }

    /**
     * Chức năng: Sinh dữ liệu tổng hợp chấm công mẫu cho một nhân viên trong kỳ lương.
     * Đầu vào: {@code employeeId}, {@code periodStart}, {@code periodEnd}; gắn {@code @Override} triển khai hợp đồng của interface.
     * Xử lý & Kết quả: Tạo và trả về {@link AttendanceSummaryDTO} cố định (22 công chuẩn, 21 ngày đi làm, 1 ngày phép, 4.5 giờ OT).
     */
    @Override
    public AttendanceSummaryDTO getAttendanceSummary(Long employeeId, LocalDate periodStart, LocalDate periodEnd) {
        // Dữ liệu mẫu giả lập:
        // Công chuẩn: 22 ngày, Đi làm: 21 ngày, Nghỉ phép có lương: 1 ngày (tổng đủ 22 công), OT: 4.5 giờ
        return new AttendanceSummaryDTO(
                employeeId,
                new BigDecimal("22"),
                new BigDecimal("21"),
                new BigDecimal("4.5"),
                new BigDecimal("1"),
                new BigDecimal("0")
        );
    }
}