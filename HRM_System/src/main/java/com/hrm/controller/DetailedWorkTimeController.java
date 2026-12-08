package com.hrm.controller;

import com.hrm.dto.DetailedWorkTimeDTOs.*;
import com.hrm.dto.WorkTimeDTOs.*;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.DetailedWorkTimeService;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Separate opt-in V2 routes; original controllers remain untouched. */
/**
 * Controller phiên bản V2 quản lý tạo và cập nhật ca làm việc, lịch làm việc kèm chi tiết nhiều khoảng nghỉ.
 * Đường dẫn API gốc: {@code /api/management/work-time-details}.
 * {@code @RestController}: xử lý REST API; {@code @RequestMapping}: khai báo đường dẫn gốc;
 * {@code @ConditionalOnProperty}: chỉ kích hoạt bean khi thuộc tính {@code hrm.task.api-enabled=true}.
 */
@RestController
@RequestMapping("/api/management/work-time-details")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true", matchIfMissing = false)
public class DetailedWorkTimeController {
    private final DetailedWorkTimeService service;

    /** Khởi tạo controller với service xử lý ca làm việc và lịch làm việc có chi tiết giờ nghỉ. */
    public DetailedWorkTimeController(DetailedWorkTimeService service) {
        this.service = service;
    }

    /**
     * Chức năng: Tạo mới ca làm việc kèm danh sách khoảng nghỉ chi tiết (POST /api/management/work-time-details/shifts).
     * Đầu vào: {@code @AuthenticationPrincipal} actor (tài khoản thao tác); {@code @Valid @RequestBody} body chứa thông tin ca và giờ nghỉ.
     * Xử lý & Kết quả: Gọi {@code DetailedWorkTimeService.createShift} và trả về {@code ShiftView}.
     */
    @PostMapping("/shifts")
    public ShiftView createShift(@AuthenticationPrincipal AuthenticatedAccount actor,
            @Valid @RequestBody ShiftWithBreaks body) {
        return service.createShift(actor, body);
    }

    /**
     * Chức năng: Cập nhật ca làm việc và đồng bộ lại các khoảng nghỉ chi tiết (PUT /api/management/work-time-details/shifts/{id}).
     * Đầu vào: {@code @AuthenticationPrincipal} actor; {@code @PathVariable} id (mã ca); {@code @Valid @RequestBody} body dữ liệu mới.
     * Xử lý & Kết quả: Gọi {@code DetailedWorkTimeService.updateShift} và trả về {@code ShiftView} sau cập nhật.
     */
    @PutMapping("/shifts/{id}")
    public ShiftView updateShift(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @Valid @RequestBody ShiftWithBreaks body) {
        return service.updateShift(actor, id, body);
    }

    /**
     * Chức năng: Tạo mới lịch làm việc của nhân viên kèm danh sách khoảng nghỉ chi tiết (POST /api/management/work-time-details/schedules).
     * Đầu vào: {@code @AuthenticationPrincipal} actor; {@code @Valid @RequestBody} body chứa thông tin lịch và giờ nghỉ.
     * Xử lý & Kết quả: Gọi {@code DetailedWorkTimeService.createSchedule} và trả về {@code ScheduleView}.
     */
    @PostMapping("/schedules")
    public ScheduleView createSchedule(@AuthenticationPrincipal AuthenticatedAccount actor,
            @Valid @RequestBody ScheduleWithBreaks body) {
        return service.createSchedule(actor, body);
    }

    /**
     * Chức năng: Cập nhật lịch làm việc và các khoảng nghỉ chi tiết theo mã lịch (PUT /api/management/work-time-details/schedules/{id}).
     * Đầu vào: {@code @AuthenticationPrincipal} actor; {@code @PathVariable} id (mã lịch); {@code @Valid @RequestBody} body dữ liệu mới.
     * Xử lý & Kết quả: Gọi {@code DetailedWorkTimeService.updateSchedule} và trả về {@code ScheduleView} đã cập nhật.
     */
    @PutMapping("/schedules/{id}")
    public ScheduleView updateSchedule(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @Valid @RequestBody ScheduleWithBreaks body) {
        return service.updateSchedule(actor, id, body);
    }
    // Reads here rely on original actor-authorization service being wired at API
    // level before exposure.
}
