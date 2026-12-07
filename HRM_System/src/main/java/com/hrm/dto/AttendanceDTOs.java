
package com.hrm.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Lớp bao (wrapper) gom nhóm các DTO dùng cho nghiệp vụ quản lý và tra cứu chấm công.
 * Thiết kế dạng final class với constructor private để không cho phép khởi tạo đối tượng trực tiếp.
 */
public final class AttendanceDTOs {

    // Constructor riêng tư ngăn khởi tạo instance cho lớp tiện ích chứa DTO
    private AttendanceDTOs() {
    }

    // HR / Quản lý nhập chấm công thủ công
    /**
     * DTO nhận dữ liệu khi HR hoặc quản lý nhập/tạo bản ghi chấm công thủ công cho nhân viên.
     */
    public record AttendanceInput(
        // ID nhân viên được chấm công (bắt buộc, @NotNull)
        @NotNull Long employeeId,
        // ID ca làm việc theo lịch phân ca (có thể null nếu chấm công ngoài ca cố định)
        Long scheduleId,
        // Ngày làm việc cần ghi nhận chấm công (bắt buộc, @NotNull)
        @NotNull LocalDate workDate,
        // Thời điểm vào ca thực tế (check-in)
        LocalDateTime actualStart,
        // Thời điểm tan ca thực tế (check-out)
        LocalDateTime actualEnd,
        // Số phút nghỉ giải lao thực tế (không được âm, @Min(0))
        @Min(0) int actualBreakMinutes,
        // Kết quả chấm công (ví dụ: PRESENT, LATE, ABSENT...; bắt buộc, @NotBlank)
        @NotBlank String attendanceResult,
        // Lý do nhập hoặc ghi chú điều chỉnh (nếu có)
        String correctionReason
    ) {
    }

    // HR / Quản lý điều chỉnh chấm công
    /**
     * DTO nhận dữ liệu khi HR hoặc quản lý hiệu chỉnh lại bản ghi chấm công đã có.
     */
    public record AttendanceCorrection(
        // Thời điểm vào ca thực tế sau điều chỉnh
        LocalDateTime actualStart,
        // Thời điểm tan ca thực tế sau điều chỉnh
        LocalDateTime actualEnd,
        // Số phút nghỉ giải lao thực tế sau điều chỉnh (tối thiểu 0 phút, @Min(0))
        @Min(0) int actualBreakMinutes,
        // Kết quả chấm công sau điều chỉnh (bắt buộc, @NotBlank)
        @NotBlank String attendanceResult,
        // Lý do chỉnh sửa chấm công (bắt buộc nhập để phục vụ đối soát và kiểm toán)
        @NotBlank String correctionReason
    ) {
    }

    // Kết quả trả về khi xem bản ghi chấm công
    /**
     * DTO trả về thông tin chi tiết một bản ghi chấm công kèm trạng thái xác nhận/phê duyệt.
     */
    public record AttendanceView(
        // ID bản ghi chấm công
        long attendanceId,
        // ID nhân viên
        long employeeId,
        // ID lịch phân ca liên kết (nếu có)
        Long scheduleId,
        // Ngày làm việc
        LocalDate workDate,
        // Giờ vào thực tế
        LocalDateTime actualStart,
        // Giờ ra thực tế
        LocalDateTime actualEnd,
        // Số phút nghỉ giữa ca thực tế
        int actualBreakMinutes,
        // Kết quả chấm công (đủ công, đi muộn, vắng mặt...)
        String attendanceResult,
        // Trạng thái xác minh/duyệt chấm công (chờ duyệt, đã xác nhận...)
        String verificationStatus,
        // ID tài khoản quản lý/HR đã xác nhận bản ghi
        Long confirmedBy,
        // Thời điểm xác nhận bản ghi chấm công
        LocalDateTime confirmedAt,
        // Lý do điều chỉnh gần nhất (nếu có)
        String correctionReason
    ) {
    }
}
