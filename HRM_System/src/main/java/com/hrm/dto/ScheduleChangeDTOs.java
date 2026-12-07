package com.hrm.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * DTOs for a proposed replacement schedule. No database write is performed by
 * these records.
 */
/**
 * Lớp tổng hợp các DTO phục vụ nghiệp vụ đề xuất thay đổi hoặc thay thế lịch làm việc.
 * Các record bên trong chỉ dùng để truyền tải dữ liệu đề xuất, không thực hiện ghi trực tiếp vào cơ sở dữ liệu.
 */
public final class ScheduleChangeDTOs {
    /**
     * Chức năng: Constructor private ngăn việc khởi tạo đối tượng từ lớp tiện ích chứa DTO.
     * Đầu vào: Không có tham số.
     * Xử lý & Kết quả: Không xử lý gì, chỉ khóa quyền tạo instance từ bên ngoài.
     */
    private ScheduleChangeDTOs() {
    }

    /**
     * Record biểu diễn một khoảng thời gian nghỉ giải lao trong lịch làm việc đề xuất.
     * Gồm thời điểm bắt đầu nghỉ (start) và thời điểm kết thúc nghỉ (end).
     */
    public record BreakWindow(LocalDateTime start, LocalDateTime end) {
    }

    /**
     * Record chứa thông tin chi tiết của một đề xuất điều chỉnh/thay thế lịch làm việc:
     * scheduleId (ID lịch gốc), proposedShiftId (ID ca đề xuất), proposedStart/proposedEnd (khung giờ mới),
     * proposedBreaks (danh sách khoảng nghỉ đề xuất) và reason (lý do đổi lịch).
     */
    public record Proposal(
            long scheduleId,
            Long proposedShiftId,
            LocalDateTime proposedStart,
            LocalDateTime proposedEnd,
            List<BreakWindow> proposedBreaks,
            String reason) {
    }
}
