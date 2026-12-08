package com.hrm.dto;

import java.time.*;
import jakarta.validation.constraints.*;

/** New request/response contracts, no changes to the existing entities. */
/**
 * Lớp tổng hợp các DTO Request/Response cho nghiệp vụ quản lý ca làm việc, lập lịch và tổng hợp giờ công tính lương.
 * Các record được thiết kế tách biệt để giữ nguyên cấu trúc các Entity hiện có.
 */
public final class WorkTimeDTOs {
  /**
   * Chức năng: Constructor private ngăn việc khởi tạo đối tượng từ lớp chứa DTO.
   * Đầu vào: Không có tham số.
   * Xử lý & Kết quả: Không xử lý gì, chỉ khóa quyền tạo instance từ bên ngoài.
   */
  private WorkTimeDTOs() {
  }

  /**
   * Record DTO đầu vào khi tạo hoặc cập nhật ca làm việc.
   * Ràng buộc kiểm tra: @NotBlank cho mã/tên ca (shiftCode, shiftName), @NotNull cho giờ bắt đầu/kết thúc (startTime, endTime),
   * @Min(0) @Max(1) cho endDayOffset (0: kết thúc trong ngày, 1: ca qua đêm), @Min(0) cho số phút nghỉ (breakMinutes), kèm trạng thái active.
   */
  public record ShiftInput(@NotBlank String shiftCode, @NotBlank String shiftName,
      @NotNull LocalTime startTime, @NotNull LocalTime endTime,
      @Min(0) @Max(1) int endDayOffset, @Min(0) int breakMinutes, boolean active) {
  }

  /**
   * Record DTO trả về thông tin chi tiết của một ca làm việc cho giao diện/API.
   * Chứa mã định danh shiftId cùng các thông số giờ làm, độ lệch ngày qua đêm, thời gian nghỉ và trạng thái kích hoạt.
   */
  public record ShiftView(long shiftId, String shiftCode, String shiftName, LocalTime startTime,
      LocalTime endTime, int endDayOffset, int breakMinutes, boolean active) {
  }

  /**
   * Record DTO đầu vào để phân công lịch làm việc dự kiến cho nhân viên.
   * Ràng buộc kiểm tra: @NotNull cho employeeId, plannedStart, plannedEnd; @Min(0) cho plannedBreakMinutes; shiftId và note có thể tùy chọn.
   */
  public record ScheduleInput(@NotNull Long employeeId, Long shiftId, @NotNull LocalDateTime plannedStart,
      @NotNull LocalDateTime plannedEnd, @Min(0) int plannedBreakMinutes, String note) {
  }

  /**
   * Record DTO trả về thông tin lịch làm việc đã lập của nhân viên.
   * Bao gồm scheduleId, employeeId, shiftId, ngày làm việc (workDate), khung giờ dự kiến, số phút nghỉ và ghi chú.
   */
  public record ScheduleView(long scheduleId, long employeeId, Long shiftId, LocalDate workDate,
      LocalDateTime plannedStart, LocalDateTime plannedEnd, int plannedBreakMinutes, String note) {
  }

  /**
   * Record DTO tổng hợp dữ liệu giờ công phục vụ tính lương theo từng nhân viên (employeeId),
   * gồm tổng số phút đi làm thực tế (attendanceMinutes) và tổng số phút tăng ca (overtimeMinutes).
   */
  public record PayrollHours(long employeeId, long attendanceMinutes, long overtimeMinutes) {
  }
}
