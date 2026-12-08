package com.hrm.dto;

import java.time.LocalDateTime;
import java.util.List;
import com.hrm.dto.WorkTimeDTOs.ScheduleInput;
import com.hrm.dto.WorkTimeDTOs.ShiftInput;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Additive contracts: keep existing WorkTimeDTOs binary/source compatible. */
/**
 * Lớp tổng hợp các DTO mở rộng (dạng Java record) cho nghiệp vụ quản lý thời gian làm việc,
 * bổ sung thông tin các khoảng nghỉ giải lao cho ca làm việc và lịch làm việc mà không làm vỡ cấu trúc WorkTimeDTOs cũ.
 */
public final class DetailedWorkTimeDTOs {
    /**
     * Constructor private nhằm ngăn không cho khởi tạo đối tượng từ lớp tiện ích chỉ chứa record lồng nhau.
     */
    private DetailedWorkTimeDTOs() {
    }

    /**
     * Record biểu diễn một khoảng nghỉ tính theo phút lệch (offset) so với thời điểm bắt đầu ca làm việc.
     * - startMinute: Phút bắt đầu nghỉ; endMinute: Phút kết thúc nghỉ.
     */
    public record OffsetBreak(int startMinute, int endMinute) {
    }

    /**
     * Record biểu diễn một khoảng nghỉ gắn với mốc thời gian cụ thể trong lịch làm việc.
     * - start, end (@NotNull): Thời điểm bắt đầu và kết thúc nghỉ kiểu LocalDateTime.
     */
    public record TimedBreak(@NotNull LocalDateTime start, @NotNull LocalDateTime end) {
    }

    /**
     * Record gộp thông tin ca làm việc (ShiftInput) kèm danh sách các khoảng nghỉ theo phút (OffsetBreak).
     * Dùng @Valid để kích hoạt kiểm tra hợp lệ lồng nhau cho cả thông tin ca lẫn từng khoảng nghỉ.
     */
    public record ShiftWithBreaks(@Valid @NotNull ShiftInput shift, @NotNull List<@Valid OffsetBreak> breaks) {
    }

    /**
     * Record gộp thông tin lịch làm việc (ScheduleInput) kèm danh sách các khoảng nghỉ theo thời gian thực (TimedBreak).
     * Dùng @Valid để kiểm tra hợp lệ cho cả lịch làm việc và danh sách khoảng nghỉ đi kèm.
     */
    public record ScheduleWithBreaks(@Valid @NotNull ScheduleInput schedule, @NotNull List<@Valid TimedBreak> breaks) {
    }
}
