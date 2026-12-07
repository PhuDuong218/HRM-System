package com.hrm.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Lớp tổng hợp (container class) chứa các DTO dạng Record cho các yêu cầu nghiệp vụ của nhân viên:
 * xin nghỉ phép, xin nghỉ việc, phê duyệt/từ chối đơn từ và cấu hình chính sách tính phép.
 */
public final class EmployeeRequestDTOs {
    // Ngăn khởi tạo thể hiện vì lớp chỉ đóng vai trò nhóm các DTO tĩnh
    private EmployeeRequestDTOs() {
    }

    /**
     * Local Vietnam wall clock, matching work_schedules. Audit timestamps use UTC.
     */
    /**
     * Yêu cầu đăng ký nghỉ phép: gồm loại nghỉ phép, thời gian bắt đầu/kết thúc (giờ Việt Nam), lý do, minh chứng đính kèm và cờ nghỉ bù/xin sau (retroactive).
     */
    public record Leave(@NotNull @Positive Long leaveTypeId, @NotNull LocalDateTime leaveStart,
            @NotNull LocalDateTime leaveEnd, @NotBlank @Size(max = 1000) String reason,
            @Size(max=500) String evidenceReference, boolean retroactive) {
        /**
         * Constructor tiện ích cho trường hợp gửi đơn nghỉ phép thông thường (mặc định retroactive = false).
         */
        public Leave(Long type,LocalDateTime start,LocalDateTime end,String reason,String evidence){this(type,start,end,reason,evidence,false);}
        /**
         * Constructor tối giản không kèm tệp/liên kết minh chứng.
         */
        public Leave(Long type,LocalDateTime start,LocalDateTime end,String reason){this(type,start,end,reason,null);}
    }

    /**
     * Yêu cầu nộp đơn xin thôi việc: gồm ngày làm việc cuối cùng mong muốn (@NotNull) và lý do nghỉ việc (@NotBlank).
     */
    public record Resignation(@NotNull LocalDate requestedLastWorkingDate, @NotBlank @Size(max = 1000) String reason) {
    }

    /**
     * Dữ liệu phê duyệt đơn (ví dụ duyệt đơn nghỉ việc): cho phép chốt lại ngày làm việc cuối cùng thực tế và ghi chú phê duyệt.
     */
    public record Decision(LocalDate approvedLastWorkingDate, @Size(max = 1000) String note) {
    }

    /**
     * Dữ liệu từ chối đơn yêu cầu của nhân viên, bắt buộc ghi rõ lý do từ chối (@NotBlank).
     */
    public record Rejection(@NotBlank @Size(max = 1000) String reason) {
    }

    /**
     * Cấu hình chính sách cho loại yêu cầu/nghỉ phép: xác định có trừ vào quỹ phép năm hay không (@NotNull).
     */
    public record Policy(@NotNull Boolean consumesEntitlement) {
    }
}
