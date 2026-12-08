package com.hrm.controller;

import com.hrm.dto.AttendanceDTOs.AttendanceCorrection;
import com.hrm.dto.AttendanceDTOs.AttendanceInput;
import com.hrm.dto.AttendanceDTOs.AttendanceView;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.AttendanceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Authenticated management endpoints for attendance.
 *
 * Disabled by default, consistent with WorkScheduleController. Enabling
 * hrm.task.api-enabled must be an explicit deployment decision.
 * The Service remains the source of truth for permissions and HR scope.
 */
/**
 * Controller quản lý chấm công dành cho cấp quản lý/HR (tạo thủ công, chỉnh sửa, xác nhận và hủy xác nhận).
 * Đường dẫn API gốc: /api/attendance.
 * {@code @RestController}: đánh dấu lớp xử lý REST API và trả về dữ liệu JSON; {@code @RequestMapping}: khai báo prefix URL;
 * {@code @ConditionalOnProperty}: chỉ kích hoạt controller khi cấu hình {@code hrm.task.api-enabled=true}.
 */
@RestController
@RequestMapping("/api/attendance")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true", matchIfMissing = false)
public class AttendanceController {

    private final AttendanceService attendanceService;

    /**
     * Khởi tạo controller với AttendanceService để xử lý nghiệp vụ chấm công.
     */
    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    /**
     * Chức năng: Trích xuất và kiểm tra tính hợp lệ của ID tài khoản đang đăng nhập.
     * Đầu vào: Thông tin tài khoản đã xác thực ({@code actor}).
     * Xử lý & Kết quả: Ném lỗi 401 UNAUTHORIZED nếu chưa đăng nhập hoặc ID không hợp lệ; trả về {@code accountId}.
     */
    private static long trustedActorId(AuthenticatedAccount actor) {
        // Kiểm tra phiên đăng nhập hợp lệ trước khi thực hiện thao tác quản lý chấm công
        if (actor == null || actor.accountId() == null || actor.accountId() <= 0) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Yêu cầu đăng nhập hợp lệ");
        }
        return actor.accountId();
    }

    /**
     * Chức năng: Tạo bản ghi chấm công thủ công cho nhân viên (POST /api/attendance/manual).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người thao tác; {@code @Valid @RequestBody} kiểm tra dữ liệu đầu vào {@link AttendanceInput}.
     * Xử lý & Kết quả: Gọi {@code attendanceService.createManual} và trả về thông tin bản ghi chấm công {@link AttendanceView}.
     */
    @PostMapping("/manual")
    public AttendanceView createManual(
            @AuthenticationPrincipal AuthenticatedAccount actor,
            @Valid @RequestBody AttendanceInput body) {
        return attendanceService.createManual(body, trustedActorId(actor));
    }

    /**
     * Chức năng: Chỉnh sửa thông tin giờ công/trạng thái của một bản ghi chấm công (PUT /api/attendance/{id}/correct).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người thao tác; {@code @PathVariable} lấy ID bản ghi; {@code @Valid @RequestBody} nhận dữ liệu chỉnh sửa.
     * Xử lý & Kết quả: Gọi {@code attendanceService.correct} và trả về {@link AttendanceView} sau khi cập nhật.
     */
    @PutMapping("/{id}/correct")
    public AttendanceView correct(
            @AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id,
            @Valid @RequestBody AttendanceCorrection body) {
        return attendanceService.correct(id, body, trustedActorId(actor));
    }

    /**
     * Chức năng: Xác nhận (chốt) bản ghi chấm công hợp lệ để tính công/lương (POST /api/attendance/{id}/confirm).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người xác nhận; {@code @PathVariable} lấy ID bản ghi chấm công.
     * Xử lý & Kết quả: Gọi {@code attendanceService.confirm} và trả về {@link AttendanceView} đã được xác nhận.
     */
    @PostMapping("/{id}/confirm")
    public AttendanceView confirm(
            @AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id) {
        return attendanceService.confirm(id, trustedActorId(actor));
    }

    /**
     * The authenticated principal supplies identity; only the reason is client
     * input.
     */
    /**
     * Record DTO nhận lý do hủy xác nhận bản ghi chấm công từ phía client.
     * {@code @NotBlank}: bắt buộc phải nhập lý do (không rỗng).
     */
    public record UnconfirmRequest(@NotBlank String reason) {
    }

    /**
     * Chức năng: Hủy xác nhận bản ghi chấm công đã chốt để cho phép điều chỉnh lại (POST /api/attendance/{id}/unconfirm).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người thao tác; {@code @PathVariable} lấy ID bản ghi; {@code @Valid @RequestBody} chứa lý do hủy.
     * Xử lý & Kết quả: Gọi {@code attendanceService.unconfirm} và trả về {@link AttendanceView} sau khi mở khóa xác nhận.
     */
    @PostMapping("/{id}/unconfirm")
    public AttendanceView unconfirm(
            @AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id,
            @Valid @RequestBody UnconfirmRequest body) {
        return attendanceService.unconfirm(id, body.reason(), trustedActorId(actor));
    }
}
