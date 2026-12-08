package com.hrm.controller;

import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.ScheduleQueryService;
import com.hrm.service.ScheduleStateService;
import com.hrm.service.ScheduleStateWriteService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller quản lý trạng thái vòng đời của lịch làm việc (xem trạng thái, khóa/mở khóa chỉnh sửa, hủy lịch).
 * Định tuyến API gốc tại /api/management/schedules thông qua @RestController và @RequestMapping.
 */
@RestController
@RequestMapping("/api/management/schedules")
public class ScheduleStateController {
    /** DTO nhận lý do thực hiện thao tác thay đổi trạng thái lịch làm việc từ client. */
    public record ReasonBody(String reason) {
    }

    /** DTO trả về mã lịch làm việc (scheduleId) kèm tên trạng thái hiện tại (state). */
    public record StateResponse(long scheduleId, String state) {
    }

    private final ScheduleQueryService queries;
    private final ScheduleStateService states;
    private final ScheduleStateWriteService writes;

    /**
     * Chức năng: Khởi tạo controller quản lý trạng thái lịch làm việc.
     * Đầu vào: ScheduleQueryService (kiểm tra quyền đọc), ScheduleStateService (đọc trạng thái), ScheduleStateWriteService (ghi trạng thái).
     */
    public ScheduleStateController(ScheduleQueryService queries, ScheduleStateService states,
            ScheduleStateWriteService writes) {
        this.queries = queries;
        this.states = states;
        this.writes = writes;
    }

    /**
     * Chức năng: GET /api/management/schedules/{id}/state — Lấy trạng thái hiện tại của lịch làm việc.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id là mã lịch làm việc cần kiểm tra.
     * Xử lý & Kết quả: Kiểm tra quyền truy cập qua queries.getAuthorized, đọc trạng thái từ states.current(id) và trả về StateResponse.
     */
    @GetMapping("/{id}/state")
    public StateResponse state(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id) {
        queries.getAuthorized(actor, id);
        return new StateResponse(id, states.current(id).name());
    }

    /**
     * Chức năng: POST /api/management/schedules/{id}/lock-edit — Khóa chỉnh sửa lịch làm việc.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id; @RequestBody ReasonBody request chứa lý do khóa.
     * Xử lý & Kết quả: Gọi writes.lockEdit để chuyển trạng thái khóa và trả về StateResponse mới.
     */
    @PostMapping("/{id}/lock-edit")
    public StateResponse lock(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @RequestBody ReasonBody request) {
        return new StateResponse(id, writes.lockEdit(actor, id, request == null ? null : request.reason()).name());
    }

    /**
     * Chức năng: POST /api/management/schedules/{id}/unlock-edit — Mở khóa chỉnh sửa lịch làm việc.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id; @RequestBody ReasonBody request chứa lý do mở khóa.
     * Xử lý & Kết quả: Gọi writes.unlockEdit để mở khóa lịch và trả về StateResponse mới.
     */
    @PostMapping("/{id}/unlock-edit")
    public StateResponse unlock(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @RequestBody ReasonBody request) {
        return new StateResponse(id, writes.unlockEdit(actor, id, request == null ? null : request.reason()).name());
    }

    /**
     * Chức năng: POST /api/management/schedules/{id}/cancel — Hủy lịch làm việc.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id; @RequestBody ReasonBody request chứa lý do hủy.
     * Xử lý & Kết quả: Gọi writes.cancel để hủy lịch làm việc và trả về StateResponse với trạng thái đã hủy.
     */
    @PostMapping("/{id}/cancel")
    public StateResponse cancel(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @RequestBody ReasonBody request) {
        return new StateResponse(id, writes.cancel(actor, id, request == null ? null : request.reason()).name());
    }
}
