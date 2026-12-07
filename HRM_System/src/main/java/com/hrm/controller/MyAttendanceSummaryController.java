package com.hrm.controller;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.ConfirmedAttendancePeriodService;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller phục vụ nhân viên xem bảng tổng hợp chấm công cá nhân đã xác nhận theo khoảng thời gian.
 * Dùng {@code @RestController} để trả trực tiếp dữ liệu JSON cho cổng tự phục vụ của nhân viên.
 */
@RestController
public class MyAttendanceSummaryController {
    private final ConfirmedAttendancePeriodService service;
    /**
     * Khởi tạo controller và tiêm {@code ConfirmedAttendancePeriodService} xử lý tổng hợp kỳ công.
     */
    public MyAttendanceSummaryController(ConfirmedAttendancePeriodService service) { this.service = service; }
    /**
     * Chức năng: Lấy tổng hợp chấm công của nhân viên đang đăng nhập trong khoảng ngày chọn (GET {@code /api/me/attendance-summary}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount actor} (tài khoản hiện tại), {@code @RequestParam LocalDate from} và {@code to}.
     * Xử lý & Kết quả: Gọi {@code service.summarizeMine(actor, from, to)} và trả về {@code ConfirmedAttendancePeriodService.PeriodSummary}.
     */
    @GetMapping("/api/me/attendance-summary")
    public ConfirmedAttendancePeriodService.PeriodSummary mine(@AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam LocalDate from, @RequestParam LocalDate to) {
        return service.summarizeMine(actor, from, to);
    }
}
