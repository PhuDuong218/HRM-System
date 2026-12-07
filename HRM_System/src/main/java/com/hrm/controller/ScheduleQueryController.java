package com.hrm.controller;

import com.hrm.dto.PageResponse;
import com.hrm.dto.WorkTimeDTOs.ScheduleView;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.ScheduleQueryService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

/**
 * Controller cung cấp các API truy vấn lịch làm việc có phân trang cho nhân viên và bộ phận quản lý.
 * Đánh dấu @RestController để xử lý HTTP request và trả về kết quả JSON.
 */
@RestController
public class ScheduleQueryController {
    private final ScheduleQueryService queries;
    /**
     * Chức năng: Khởi tạo controller với service truy vấn lịch làm việc.
     * Đầu vào: ScheduleQueryService queries xử lý logic lọc, phân quyền và phân trang lịch làm việc.
     */
    public ScheduleQueryController(ScheduleQueryService queries) { this.queries = queries; }

    /**
     * Chức năng: GET /api/me/schedules — Xem danh sách lịch làm việc cá nhân của nhân viên đang đăng nhập.
     * Đầu vào: @AuthenticationPrincipal actor; @RequestParam from, to (khoảng ngày) và page (số trang, mặc định 0).
     * Xử lý & Kết quả: Gọi queries.search với chế độ chỉ xem lịch cá nhân (true) và trả về PageResponse<ScheduleView>.
     */
    @GetMapping("/api/me/schedules")
    public PageResponse<ScheduleView> mine(@AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam(defaultValue = "0") int page) {
        return queries.search(actor, null, null, from, to, page, true);
    }

    /**
     * Chức năng: GET /api/management/schedules/search — Tìm kiếm lịch làm việc phía quản lý theo nhiều tiêu chí.
     * Đầu vào: @AuthenticationPrincipal actor; @RequestParam employeeId, departmentId (tùy chọn), from, to và page (mặc định 0).
     * Xử lý & Kết quả: Gọi queries.search với chế độ quản lý (false) để lọc theo phạm vi quyền và trả về PageResponse<ScheduleView>.
     */
    @GetMapping("/api/management/schedules/search")
    public PageResponse<ScheduleView> management(@AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) Long departmentId,
            @RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam(defaultValue = "0") int page) {
        return queries.search(actor, employeeId, departmentId, from, to, page, false);
    }
}
