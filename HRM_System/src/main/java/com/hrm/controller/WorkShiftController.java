package com.hrm.controller;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.hrm.security.AuthenticatedAccount;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import com.hrm.service.WorkShiftService;
import com.hrm.service.DetailedWorkTimeService;
import com.hrm.service.WorkShiftManagementWriteService;
import com.hrm.service.WorkShiftPermissionService;
import com.hrm.dto.DetailedWorkTimeDTOs.OffsetBreak;
import jakarta.validation.constraints.NotBlank;
import com.hrm.dto.DetailedWorkTimeDTOs.ShiftWithBreaks;
import static com.hrm.dto.WorkTimeDTOs.*;

/** Disabled by default until Spring Security/JWT authorization is available. */
/**
 * Controller quản lý danh mục ca làm việc (xem, tạo/sửa kèm khung nghỉ, kích hoạt/ngừng kích hoạt, xóa, kiểm tra quyền) tại /api/management/shifts.
 * Annotation @ConditionalOnProperty chỉ kích hoạt controller khi hrm.task.api-enabled=true.
 */
@RestController
@RequestMapping("/api/management/shifts")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true", matchIfMissing = false)
public class WorkShiftController {
    private final WorkShiftService shifts;
    private final DetailedWorkTimeService detailed;
    private final WorkShiftManagementWriteService management;
    private final WorkShiftPermissionService permissions;

    /**
     * Chức năng: Khởi tạo controller với các service đọc, ghi chi tiết khung nghỉ và kiểm tra quyền ca làm việc.
     */
    public WorkShiftController(WorkShiftService shifts, DetailedWorkTimeService detailed,
            WorkShiftManagementWriteService management, WorkShiftPermissionService permissions) {
        this.shifts = shifts;
        this.detailed = detailed;
        this.management = management;
        this.permissions = permissions;
    }

    /**
     * Chức năng: GET /api/management/shifts — Lấy danh sách toàn bộ ca làm việc.
     * Đầu vào: @AuthenticationPrincipal actor.
     * Xử lý & Kết quả: Kiểm tra quyền xem qua permissions.requireView(actor) rồi gọi shifts.list().
     */
    @GetMapping
    public List<ShiftView> list(@AuthenticationPrincipal AuthenticatedAccount actor) {
        permissions.requireView(actor);
        return shifts.list();
    }

    /**
     * Chức năng: GET /api/management/shifts/{id} — Lấy thông tin cơ bản của một ca làm việc theo ID.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id là mã ca làm việc.
     * Xử lý & Kết quả: Kiểm tra quyền xem qua permissions.requireView(actor) và trả về ShiftView.
     */
    @GetMapping("/{id}")
    public ShiftView get(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id) {
        permissions.requireView(actor);
        return shifts.get(id);
    }

    /**
     * Chức năng: POST /api/management/shifts — Tạo mới ca làm việc kèm các khoảng nghỉ quy định.
     * Đầu vào: @AuthenticationPrincipal actor; @Valid @RequestBody ShiftWithBreaks body.
     * Xử lý & Kết quả: Gọi management.create(actor, body) và trả về ShiftView vừa tạo.
     */
    @PostMapping
    public ShiftView create(@AuthenticationPrincipal AuthenticatedAccount actor,
            @Valid @RequestBody ShiftWithBreaks body) {
        return management.create(actor, body);
    }

    /**
     * Chức năng: PUT /api/management/shifts/{id} — Cập nhật thông tin ca làm việc và khoảng nghỉ theo ID.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id; @Valid @RequestBody ShiftWithBreaks body.
     * Xử lý & Kết quả: Gọi management.update(actor, id, body) và trả về ShiftView đã cập nhật.
     */
    @PutMapping("/{id}")
    public ShiftView update(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @Valid @RequestBody ShiftWithBreaks body) {
        return management.update(actor, id, body);
    }

    /** DTO tổng hợp thông tin ca làm việc (shift) và danh sách các khoảng nghỉ theo độ lệch thời gian (breaks). */
    public record ShiftDetail(ShiftView shift, List<OffsetBreak> breaks) {}

    /**
     * Chức năng: GET /api/management/shifts/{id}/details — Lấy chi tiết ca làm việc kèm danh sách khung nghỉ.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id.
     * Xử lý & Kết quả: Kiểm tra quyền xem, lấy thông tin ca từ shifts.get(id) và khung nghỉ từ detailed.shiftBreaks(id) để trả về ShiftDetail.
     */
    @GetMapping("/{id}/details")
    public ShiftDetail details(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id) {
        permissions.requireView(actor);
        return new ShiftDetail(shifts.get(id), detailed.shiftBreaks(id));
    }

    /** DTO nhận lý do bắt buộc (@NotBlank) khi thực hiện thao tác thay đổi trạng thái ca làm việc. */
    public record ReasonRequest(@NotBlank String reason) {}

    /**
     * Chức năng: PATCH /api/management/shifts/{id}/deactivate — Ngừng kích hoạt (vô hiệu hóa) ca làm việc.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id; @Valid @RequestBody ReasonRequest body chứa lý do.
     * Xử lý & Kết quả: Gọi management.setActive(actor, id, false, body.reason()) và trả về ShiftView đã cập nhật.
     */
    @PatchMapping("/{id}/deactivate")
    public ShiftView deactivate(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @Valid @RequestBody WorkShiftManagementWriteController.ReasonRequest body) {
        return management.setActive(actor, id, false, body.reason());
    }

    /**
     * Chức năng: PATCH /api/management/shifts/{id}/activate — Kích hoạt lại ca làm việc.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id; @Valid @RequestBody ReasonRequest body chứa lý do.
     * Xử lý & Kết quả: Gọi management.setActive(actor, id, true, body.reason()) và trả về ShiftView đã cập nhật.
     */
    @PatchMapping("/{id}/activate")
    public ShiftView activate(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @Valid @RequestBody WorkShiftManagementWriteController.ReasonRequest body) {
        return management.setActive(actor, id, true, body.reason());
    }

    /**
     * Chức năng: DELETE /api/management/shifts/{id} — Xóa ca làm việc (hoặc tự động chuyển sang ngừng kích hoạt nếu đã được sử dụng).
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id.
     * Xử lý & Kết quả: Gọi shifts.deleteOrDeactivate(actor, id) và trả về HTTP 204 No Content.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id) {
        shifts.deleteOrDeactivate(actor, id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Chức năng: GET /api/management/shifts/capabilities — Kiểm tra quyền quản lý ca làm việc của người dùng hiện tại.
     * Đầu vào: @AuthenticationPrincipal actor.
     * Xử lý & Kết quả: Thử gọi permissions.requireManage(actor); trả về canManage=true nếu hợp lệ, hoặc false nếu bị từ chối quyền (403).
     */
    @GetMapping("/capabilities")
    public java.util.Map<String, Boolean> capabilities(@AuthenticationPrincipal AuthenticatedAccount actor) {
        try {
            permissions.requireManage(actor);
            return java.util.Map.of("canManage", true);
        } catch (org.springframework.web.server.ResponseStatusException denied) {
            // Chỉ chuyển lỗi 403 Forbidden thành canManage=false; các lỗi hệ thống khác ném lại nguyên trạng
            if (denied.getStatusCode().value() != 403) throw denied;
            return java.util.Map.of("canManage", false);
        }
    }


}
