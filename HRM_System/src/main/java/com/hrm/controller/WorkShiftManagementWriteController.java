package com.hrm.controller;

import com.hrm.dto.DetailedWorkTimeDTOs.ShiftWithBreaks;
import com.hrm.dto.WorkTimeDTOs.ShiftView;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.WorkShiftManagementWriteService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Dedicated endpoints while legacy task APIs remain disabled. */
/**
 * Controller xử lý các thao tác ghi (tạo mới, chỉnh sửa, đổi tên, kích hoạt/vô hiệu hóa) đối với ca làm việc mẫu.
 * Đường dẫn API gốc: {@code /api/management/shifts} ({@code @RestController}, {@code @RequestMapping}).
 * Annotation {@code @ConditionalOnProperty} đảm bảo controller này chỉ được kích hoạt khi API task cũ đang tắt
 * ({@code hrm.task.api-enabled=false} hoặc chưa được cấu hình).
 */
@RestController
@RequestMapping("/api/management/shifts")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "false", matchIfMissing = true)
public class WorkShiftManagementWriteController {
    private final WorkShiftManagementWriteService service;
    @SuppressWarnings("unused")
    private final com.hrm.service.WorkShiftPermissionService permissions;

    /**
     * Hàm khởi tạo controller với service xử lý ghi ca làm việc và service kiểm tra quyền.
     *
     * @param service Service nghiệp vụ tạo/cập nhật/bật tắt ca làm việc.
     * @param permissions Service phân quyền thao tác trên ca làm việc.
     */
    public WorkShiftManagementWriteController(WorkShiftManagementWriteService service,
            com.hrm.service.WorkShiftPermissionService permissions) {
        this.service = service;
        this.permissions = permissions;
    }

    /**
     * DTO dạng record nhận lý do khi thực hiện kích hoạt hoặc ngừng kích hoạt ca làm việc.
     * Trường {@code reason} bắt buộc không được để trống nhờ annotation {@code @NotBlank}.
     */
    public record ReasonRequest(@NotBlank String reason) {
    }

    /**
     * Chức năng: {@code POST /api/management/shifts} — Tạo mới một ca làm việc kèm các khoảng nghỉ giải lao.
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản đang đăng nhập ({@code actor});
     * {@code @Valid @RequestBody} kiểm tra tính hợp lệ và ánh xạ JSON đầu vào sang {@link ShiftWithBreaks}.
     * Xử lý & Kết quả: Gọi {@code service.create(actor, input)} để kiểm tra quyền, lưu ca làm việc và trả về {@link ShiftView}.
     */
    @PostMapping
    public ShiftView create(@AuthenticationPrincipal AuthenticatedAccount actor,
            @Valid @RequestBody ShiftWithBreaks input) {
        return service.create(actor, input);
    }

    /**
     * Chức năng: {@code PUT /api/management/shifts/{id}} — Cập nhật toàn bộ thông tin ca làm việc và giờ nghỉ theo {@code id}.
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người thực hiện; {@code @PathVariable} lấy {@code id} ca từ URL;
     * {@code @Valid @RequestBody} kiểm tra hợp lệ dữ liệu {@link ShiftWithBreaks}.
     * Xử lý & Kết quả: Gọi {@code service.update(actor, id, input)} và trả về {@link ShiftView} sau khi cập nhật.
     */
    @PutMapping("/{id}")
    public ShiftView update(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id, @Valid @RequestBody ShiftWithBreaks input) {
        return service.update(actor, id, input);
    }

    /**
     * DTO dạng record nhận tên ca làm việc mới khi cập nhật thông tin cơ bản.
     * Trường {@code shiftName} bắt buộc có nội dung nhờ annotation {@code @NotBlank}.
     */
    public record BasicInfoRequest(@NotBlank String shiftName) {
    }

    /**
     * Chức năng: {@code PATCH /api/management/shifts/{id}/basic-info} — Cập nhật nhanh tên ca làm việc mà không thay đổi khung giờ.
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản thao tác; {@code @PathVariable} lấy {@code id} ca làm việc;
     * {@code @Valid @RequestBody} nhận {@link BasicInfoRequest} chứa tên ca mới.
     * Xử lý & Kết quả: Gọi {@code service.updateBasicInfo(actor, id, input.shiftName())} và trả về {@link ShiftView}.
     */
    @PatchMapping("/{id}/basic-info")
    public ShiftView updateBasicInfo(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id, @Valid @RequestBody BasicInfoRequest input) {
        return service.updateBasicInfo(actor, id, input.shiftName());
    }

    /**
     * Chức năng: {@code PATCH /api/management/shifts/{id}/deactivate} — Ngừng kích hoạt (vô hiệu hóa) ca làm việc kèm lý do.
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người thao tác; {@code @PathVariable} lấy {@code id} ca làm việc;
     * {@code @Valid @RequestBody} nhận {@link ReasonRequest} chứa lý do ngừng áp dụng.
     * Xử lý & Kết quả: Gọi {@code service.setActive(actor, id, false, input.reason())} và trả về {@link ShiftView} đã cập nhật trạng thái.
     */
    @PatchMapping("/{id}/deactivate")
    public ShiftView deactivate(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id, @Valid @RequestBody ReasonRequest input) {
        return service.setActive(actor, id, false, input.reason());
    }

    /**
     * Chức năng: {@code PATCH /api/management/shifts/{id}/activate} — Kích hoạt lại ca làm việc đang bị vô hiệu hóa kèm lý do.
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người thao tác; {@code @PathVariable} lấy {@code id} ca làm việc;
     * {@code @Valid @RequestBody} nhận {@link ReasonRequest} chứa lý do kích hoạt lại.
     * Xử lý & Kết quả: Gọi {@code service.setActive(actor, id, true, input.reason())} và trả về {@link ShiftView} đã cập nhật trạng thái.
     */
    @PatchMapping("/{id}/activate")
    public ShiftView activate(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id, @Valid @RequestBody ReasonRequest input) {
        return service.setActive(actor, id, true, input.reason());
    }
}
