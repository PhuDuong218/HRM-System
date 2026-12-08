package com.hrm.service.provider;

import com.hrm.dto.AttendanceSummaryDTO;
import java.time.LocalDate;

/**
 * P-07: Interface cung cấp số liệu chấm công, tăng ca và nghỉ phép.
 * Đóng vai trò lớp trừu tượng tách biệt engine tính lương khỏi nguồn dữ liệu chấm công (dữ liệu thực từ DB hoặc dữ liệu giả lập mock).
 */
public interface AttendanceDataProvider {
    /**
     * Chức năng: Đánh dấu nguồn dữ liệu có phải là dữ liệu giả lập (mock/synthetic) hay không.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Mặc định trả về {@code false} (dữ liệu thật); các lớp Mock sẽ ghi đè trả về {@code true}.
     */
    default boolean isSynthetic() { return false; }

    /**
     * Lấy tổng hợp ngày công, giờ OT và ngày nghỉ của một nhân viên trong kỳ.
     * Chức năng: Truy xuất bảng tổng hợp công làm đầu vào cho bước tính lương theo kỳ.
     * Đầu vào: Mã nhân viên {@code employeeId}, ngày bắt đầu kỳ {@code periodStart} và ngày kết thúc kỳ {@code periodEnd}.
     * Xử lý & Kết quả: Trả về {@link AttendanceSummaryDTO} chứa công chuẩn, công thực tế, giờ OT và số ngày nghỉ phép.
     */
    AttendanceSummaryDTO getAttendanceSummary(Long employeeId, LocalDate periodStart, LocalDate periodEnd);
}