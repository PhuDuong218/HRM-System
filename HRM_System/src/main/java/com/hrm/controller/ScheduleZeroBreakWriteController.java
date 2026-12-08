package com.hrm.controller;

import com.hrm.dto.WorkTimeDTOs.ScheduleInput;
import com.hrm.dto.WorkTimeDTOs.ScheduleView;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.ScheduleZeroBreakWriteService;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Dedicated writes without enabling every legacy hrm.task API. */
/**
 * Controller xử lý tạo và cập nhật lịch làm việc dạng đơn giản (không chia khung nghỉ giữa ca) tại /api/management/schedules.
 * Annotation @ConditionalOnProperty kích hoạt controller này khi hrm.task.api-enabled=false hoặc không được cấu hình.
 */
@RestController
@RequestMapping("/api/management/schedules")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "false", matchIfMissing = true)
public class ScheduleZeroBreakWriteController {
    private final ScheduleZeroBreakWriteService service;

    /**
     * Chức năng: Khởi tạo controller với service ghi lịch làm việc không khung nghỉ.
     * Đầu vào: ScheduleZeroBreakWriteService service xử lý nghiệp vụ kiểm tra và lưu lịch.
     */
    public ScheduleZeroBreakWriteController(ScheduleZeroBreakWriteService service) {
        this.service = service;
    }

    /**
     * Chức năng: GET /api/management/schedules/capabilities — Kiểm tra quyền quản lý lịch làm việc của tài khoản hiện tại.
     * Đầu vào: @AuthenticationPrincipal actor.
     * Xử lý & Kết quả: Gọi service.canManage(actor) và trả về Map chứa cờ canManage (true/false).
     */
    @GetMapping("/capabilities")
    public java.util.Map<String, Boolean> capabilities(@AuthenticationPrincipal AuthenticatedAccount actor) {
        return java.util.Map.of("canManage", service.canManage(actor));
    }

    /**
     * Chức năng: POST /api/management/schedules — Tạo mới một lịch làm việc (không kèm khung nghỉ).
     * Đầu vào: @AuthenticationPrincipal actor; @Valid @RequestBody ScheduleInput input kiểm tra tính hợp lệ dữ liệu.
     * Xử lý & Kết quả: Gọi service.create(actor, input) và trả về ScheduleView vừa tạo.
     */
    @PostMapping
    public ScheduleView create(@AuthenticationPrincipal AuthenticatedAccount actor,
            @Valid @RequestBody ScheduleInput input) {
        return service.create(actor, input);
    }

    /**
     * Chức năng: PUT /api/management/schedules/{id} — Cập nhật thông tin lịch làm việc theo ID.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id; @Valid @RequestBody ScheduleInput input.
     * Xử lý & Kết quả: Gọi service.update(actor, id, input) và trả về ScheduleView sau khi cập nhật.
     */
    @PutMapping("/{id}")
    public ScheduleView update(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @Valid @RequestBody ScheduleInput input) {
        return service.update(actor, id, input);
    }
}
