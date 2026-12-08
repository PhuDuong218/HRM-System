package com.hrm.controller;

import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.AttendanceSelfClockService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Endpoints opt in with the existing hrm.task.api-enabled deployment gate. */
/**
 * Controller cho phép nhân viên tự thực hiện chấm công vào/ra (check-in / check-out) theo ca làm việc.
 * Đường dẫn API gốc: /api/attendance/self.
 * {@code @RestController}, {@code @RequestMapping}: khai báo API tự chấm công;
 * {@code @ConditionalOnProperty}: chỉ bật khi {@code hrm.task.api-enabled=true}.
 */
@RestController
@RequestMapping("/api/attendance/self")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true", matchIfMissing = false)
public class AttendanceSelfClockController {
    private final AttendanceSelfClockService service;

    /**
     * Khởi tạo controller với {@link AttendanceSelfClockService}.
     */
    public AttendanceSelfClockController(AttendanceSelfClockService service) {
        this.service = service;
    }

    /**
     * Chức năng: Lấy và xác thực ID tài khoản từ principal của phiên đăng nhập.
     * Đầu vào: Thông tin tài khoản đã xác thực ({@code principal}).
     * Xử lý & Kết quả: Ném lỗi 401 UNAUTHORIZED nếu chưa đăng nhập hoặc ID không hợp lệ; trả về {@code accountId}.
     */
    private long account(AuthenticatedAccount principal) {
        // Kiểm tra thông tin xác thực trước khi cho phép nhân viên chấm công
        if (principal == null || principal.accountId() == null || principal.accountId() <= 0)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
        return principal.accountId();
    }

    /**
     * Chức năng: Nhân viên tự chấm công vào ca (POST /api/attendance/self/{scheduleId}/check-in).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy nhân viên đăng nhập; {@code @PathVariable} lấy {@code scheduleId}.
     * Xử lý & Kết quả: Gọi {@code service.checkIn} và trả về sự kiện chấm công {@link AttendanceSelfClockService.ClockEvent}.
     */
    @PostMapping("/{scheduleId}/check-in")
    public AttendanceSelfClockService.ClockEvent checkIn(@AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable long scheduleId) {
        return service.checkIn(account(principal), scheduleId);
    }

    /**
     * Chức năng: Nhân viên tự chấm công ra ca (POST /api/attendance/self/{scheduleId}/check-out).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy nhân viên đăng nhập; {@code @PathVariable} lấy {@code scheduleId}.
     * Xử lý & Kết quả: Gọi {@code service.checkOut} và trả về sự kiện chấm công {@link AttendanceSelfClockService.ClockEvent}.
     */
    @PostMapping("/{scheduleId}/check-out")
    public AttendanceSelfClockService.ClockEvent checkOut(@AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable long scheduleId) {
        return service.checkOut(account(principal), scheduleId);
    }
}
