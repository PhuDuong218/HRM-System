package com.hrm.controller;

import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.AttendanceManagementReadOnlyQueryService;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Authenticated management-only GET; no writes and no dependency on task
 * write-API gate.
 */
/**
 * Controller chỉ đọc (Read-only) phục vụ cấp quản lý tra cứu dữ liệu chấm công trong phạm vi quản lý.
 * Đường dẫn API gốc: /api/management/attendance.
 * {@code @RestController}, {@code @RequestMapping}: cung cấp endpoint GET độc lập, không phụ thuộc cờ bật/tắt ghi dữ liệu.
 */
@RestController
@RequestMapping("/api/management/attendance")
public class AttendanceManagementReadOnlyController {
    private final AttendanceManagementReadOnlyQueryService query;

    /**
     * Khởi tạo controller với service truy vấn chỉ đọc {@link AttendanceManagementReadOnlyQueryService}.
     */
    public AttendanceManagementReadOnlyController(AttendanceManagementReadOnlyQueryService query) {
        this.query = query;
    }

    /**
     * Chức năng: Tìm kiếm và phân trang danh sách bản ghi chấm công theo khoảng ngày và bộ lọc (GET /api/management/attendance).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản quản lý; các {@code @RequestParam} lọc theo {@code from}, {@code to}, {@code employeeId}, {@code verificationStatus}, {@code page}, {@code size}.
     * Xử lý & Kết quả: Kiểm tra đăng nhập hợp lệ rồi gọi {@code query.search} để trả về trang kết quả chấm công.
     */
    @GetMapping
    public AttendanceManagementReadOnlyQueryService.Page search(
            @AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam LocalDate from,
            @RequestParam LocalDate to,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String verificationStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        // Từ chối truy cập nếu người dùng chưa đăng nhập hợp lệ
        if (actor == null || actor.accountId() == null || actor.accountId() <= 0)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
        return query.search(actor.accountId(), from, to, employeeId, verificationStatus, page, size);
    }
}
