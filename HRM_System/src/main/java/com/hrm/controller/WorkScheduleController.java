package com.hrm.controller;

import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import java.time.LocalDate;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.ScheduleQueryService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.hrm.service.WorkScheduleService;
import com.hrm.service.DetailedWorkTimeService;
import com.hrm.dto.DetailedWorkTimeDTOs.ScheduleWithBreaks;
import static com.hrm.dto.WorkTimeDTOs.*;

/** Disabled by default until Spring Security/JWT authorization is available. */
/**
 * Controller quản lý lịch làm việc (hỗ trợ đầy đủ khung giờ nghỉ giữa ca) tại /api/management/schedules.
 * Annotation @ConditionalOnProperty chỉ bật controller này khi hrm.task.api-enabled=true.
 */
@RestController
@RequestMapping("/api/management/schedules")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true", matchIfMissing = false)
public class WorkScheduleController {
    @SuppressWarnings("unused")
    private final WorkScheduleService schedules;
    private final DetailedWorkTimeService detailed;
    private final ScheduleQueryService queries;

    /**
     * Chức năng: Khởi tạo controller quản lý lịch làm việc với các service nghiệp vụ và truy vấn lịch.
     */
    public WorkScheduleController(WorkScheduleService schedules, ScheduleQueryService queries,
            DetailedWorkTimeService detailed) {
        this.schedules = schedules;
        this.detailed = detailed;
        this.queries = queries;
    }

    /**
     * Chức năng: GET /api/management/schedules — Lấy danh sách lịch làm việc của một nhân viên trong khoảng ngày (tối đa 10 bản ghi).
     * Đầu vào: @AuthenticationPrincipal actor; @RequestParam employeeId, from, to.
     * Xử lý & Kết quả: Truy vấn trang đầu qua queries.search(...); nếu tổng số vượt quá 10 bản ghi thì ném 400 Bad Request, ngược lại trả về List<ScheduleView>.
     */
    @GetMapping
    public List<ScheduleView> list(@AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam long employeeId, @RequestParam LocalDate from,
            @RequestParam LocalDate to) {
        var first = queries.search(actor, employeeId, null, from, to, 0, false);
        // Chặn trả về trực tiếp nếu vượt ngưỡng 10 bản ghi, yêu cầu dùng API /search có phân trang
        if (first.totalElements() > 10) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Kết quả vượt 10 bản ghi. Sử dụng API /search có phân trang");
        }
        return first.items();
    }

    /**
     * Chức năng: GET /api/management/schedules/{id} — Lấy thông tin chi tiết một lịch làm việc theo ID.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id là mã lịch làm việc.
     * Xử lý & Kết quả: Gọi queries.getAuthorized(actor, id) để kiểm tra quyền và trả về ScheduleView.
     */
    @GetMapping("/{id}")
    public ScheduleView get(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id) {
        return queries.getAuthorized(actor, id);
    }

    /**
     * Chức năng: POST /api/management/schedules — Tạo mới lịch làm việc kèm các khung giờ nghỉ giữa ca.
     * Đầu vào: @AuthenticationPrincipal actor; @Valid @RequestBody ScheduleWithBreaks body kiểm tra hợp lệ dữ liệu đầu vào.
     * Xử lý & Kết quả: Gọi detailed.createSchedule(actor, body) và trả về ScheduleView vừa tạo.
     */
    @PostMapping
    public ScheduleView create(@AuthenticationPrincipal AuthenticatedAccount actor,
            @Valid @RequestBody ScheduleWithBreaks body) {
        return detailed.createSchedule(actor, body);
    }

    /**
     * Chức năng: PUT /api/management/schedules/{id} — Cập nhật lịch làm việc và danh sách khung giờ nghỉ theo ID.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id; @Valid @RequestBody ScheduleWithBreaks body.
     * Xử lý & Kết quả: Gọi detailed.updateSchedule(actor, id, body) và trả về ScheduleView sau khi cập nhật.
     */
    @PutMapping("/{id}")
    public ScheduleView update(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id, @Valid @RequestBody ScheduleWithBreaks body) {
        return detailed.updateSchedule(actor, id, body);
    }
}
