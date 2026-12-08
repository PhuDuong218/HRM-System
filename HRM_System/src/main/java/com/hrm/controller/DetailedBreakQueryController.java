package com.hrm.controller;

import com.hrm.dto.DetailedWorkTimeDTOs.OffsetBreak;
import com.hrm.dto.DetailedWorkTimeDTOs.TimedBreak;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.DetailedWorkTimeService;
import com.hrm.service.ScheduleQueryService;
import com.hrm.service.WorkShiftPermissionService;
import com.hrm.service.WorkShiftService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Read-only detailed breaks with the same live authorization checks as existing
 * APIs.
 */
/**
 * Controller chỉ đọc (read-only) dùng để truy vấn chi tiết các khoảng nghỉ giữa ca và lịch làm việc.
 * Đường dẫn API gốc: {@code /api/management/work-time-details}.
 * {@code @RestController}: xử lý REST API; {@code @RequestMapping}: gắn tiền tố URL;
 * {@code @ConditionalOnProperty}: chỉ bật controller này khi cấu hình {@code hrm.task.api-enabled=true}.
 */
@RestController
@RequestMapping("/api/management/work-time-details")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true", matchIfMissing = false)
public class DetailedBreakQueryController {
    /** Record trả về danh sách các khoảng nghỉ theo độ lệch thời gian của một ca làm việc ({@code shiftId}). */
    public record ShiftBreaks(long shiftId, List<OffsetBreak> breaks) {
    }

    /** Record trả về trạng thái dữ liệu giờ nghỉ ({@code breakDetailStatus}) và danh sách khoảng nghỉ theo giờ của lịch làm việc ({@code scheduleId}). */
    public record ScheduleBreaks(long scheduleId, String breakDetailStatus, List<TimedBreak> breaks) {
    }

    private final DetailedWorkTimeService details;
    private final WorkShiftService shifts;
    private final WorkShiftPermissionService shiftPermissions;
    private final ScheduleQueryService scheduleQueries;
    private final JdbcTemplate db;

    /** Khởi tạo controller với các service chi tiết giờ làm, ca làm việc, phân quyền, truy vấn lịch và JdbcTemplate. */
    public DetailedBreakQueryController(DetailedWorkTimeService details, WorkShiftService shifts,
            WorkShiftPermissionService shiftPermissions, ScheduleQueryService scheduleQueries, JdbcTemplate db) {
        this.details = details;
        this.shifts = shifts;
        this.shiftPermissions = shiftPermissions;
        this.scheduleQueries = scheduleQueries;
        this.db = db;
    }

    /** Restricted to active HR/ADMIN shift managers, not an anonymous lookup. */
    /**
     * Chức năng: Lấy chi tiết các khoảng nghỉ của một ca làm việc (GET /api/management/work-time-details/shifts/{id}/breaks).
     * Đầu vào: {@code @AuthenticationPrincipal} actor (tài khoản đang đăng nhập); {@code @PathVariable} id (mã ca làm việc).
     * Xử lý & Kết quả: Kiểm tra quyền quản lý ca của HR/ADMIN, kiểm tra tồn tại ca làm việc và trả về {@code ShiftBreaks}.
     */
    @GetMapping("/shifts/{id}/breaks")
    public ShiftBreaks shiftBreaks(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id) {
        // Bắt buộc người gọi phải là quản lý ca (HR/ADMIN) đang hoạt động
        shiftPermissions.requireManage(actor);
        shifts.get(id); // Reject unknown shift before returning detail rows.
        return new ShiftBreaks(id, details.shiftBreaks(id));
    }

    /** Employee sees own schedule; HR sees scoped schedule; ADMIN sees all. */
    /**
     * Chức năng: Lấy chi tiết các khoảng nghỉ của một lịch làm việc theo phân quyền phạm vi (GET /api/management/work-time-details/schedules/{id}/breaks).
     * Đầu vào: {@code @AuthenticationPrincipal} actor; {@code @PathVariable} id (mã lịch làm việc).
     * Xử lý & Kết quả: Kiểm tra quyền xem lịch qua {@code ScheduleQueryService.getAuthorized}, truy vấn SQL lấy {@code break_detail_status}, sau đó trả về {@code ScheduleBreaks}.
     */
    @GetMapping("/schedules/{id}/breaks")
    public ScheduleBreaks scheduleBreaks(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id) {
        // Kiểm tra quyền truy cập lịch: nhân viên xem lịch của mình, HR xem theo phạm vi, ADMIN xem tất cả
        scheduleQueries.getAuthorized(actor, id);
        // Truy vấn trực tiếp trạng thái chi tiết giờ nghỉ của lịch làm việc từ bảng dbo.work_schedules
        List<String> statuses = db.query(
                "SELECT break_detail_status FROM dbo.work_schedules WHERE schedule_id=?",
                (rs, rowNum) -> rs.getString(1), id);
        // Nếu không tìm thấy đúng 1 bản ghi lịch thì trả về lỗi 404 Not Found
        if (statuses.size() != 1) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Schedule not found");
        }
        // An empty list means no detail rows. LEGACY_UNVERIFIED must never be
        // interpreted as a verified break-free schedule by consumers.
        return new ScheduleBreaks(id, statuses.get(0), details.scheduleBreaks(id));
    }
}
