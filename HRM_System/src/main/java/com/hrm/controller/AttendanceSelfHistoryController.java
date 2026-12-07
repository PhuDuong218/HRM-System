package com.hrm.controller;

import java.time.LocalDate;
import java.util.List;

import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.AttendanceSelfHistoryQueryService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Optional authenticated, read-only endpoint; no client-provided employee ID.
 */
/**
 * Controller chỉ đọc giúp nhân viên tự tra cứu lịch sử chấm công cá nhân (không nhận {@code employeeId} từ client để chống xem trộm).
 * Đường dẫn API gốc: /api/attendance/self/history.
 * {@code @RestController}, {@code @RequestMapping}: khai báo API lịch sử chấm công cá nhân;
 * {@code @ConditionalOnProperty}: chỉ bật khi {@code hrm.task.api-enabled=true}.
 */
@RestController
@RequestMapping("/api/attendance/self/history")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true", matchIfMissing = false)
public class AttendanceSelfHistoryController {
    private final AttendanceSelfHistoryQueryService history;

    /**
     * Khởi tạo controller với {@link AttendanceSelfHistoryQueryService}.
     */
    public AttendanceSelfHistoryController(AttendanceSelfHistoryQueryService history) {
        this.history = history;
    }

    /**
     * Chức năng: Lấy danh sách lịch sử chấm công của chính nhân viên đang đăng nhập theo khoảng ngày (GET /api/attendance/self/history).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản đang đăng nhập; {@code @RequestParam} nhận {@code from}, {@code to}, {@code page}, {@code size}.
     * Xử lý & Kết quả: Kiểm tra phiên đăng nhập hợp lệ rồi gọi {@code history.findMine} trả về danh sách {@link AttendanceSelfHistoryQueryService.HistoryItem}.
     */
    @GetMapping
    public List<AttendanceSelfHistoryQueryService.HistoryItem> mine(
            @AuthenticationPrincipal AuthenticatedAccount principal,
            @RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        // Từ chối truy cập nếu chưa đăng nhập hợp lệ
        if (principal == null || principal.accountId() == null || principal.accountId() <= 0) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
        }
        return history.findMine(principal.accountId(), from, to, page, size);
    }
}
