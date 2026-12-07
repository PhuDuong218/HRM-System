package com.hrm.controller;

import com.hrm.dto.AttendanceDTOs.AttendanceCorrection;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.AttendanceCorrectionRequestService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Draft endpoints; not enabled by default. */
/**
 * Controller tiếp nhận và xử lý phê duyệt các yêu cầu điều chỉnh chấm công của nhân viên.
 * Đường dẫn API gốc: /api/management/attendance-correction-requests.
 * {@code @RestController}, {@code @RequestMapping}: khai báo REST API quản lý yêu cầu điều chỉnh công;
 * {@code @ConditionalOnProperty}: chỉ bật endpoint khi {@code hrm.task.api-enabled=true}.
 */
@RestController
@RequestMapping("/api/management/attendance-correction-requests")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true")
public class AttendanceCorrectionRequestController {
    /**
     * Record DTO chứa dữ liệu gửi yêu cầu điều chỉnh chấm công gồm mã bản ghi và nội dung cần sửa.
     */
    public record Submit(long attendanceId, AttendanceCorrection correction) {
    }

    /**
     * Record DTO chứa quyết định phê duyệt ({@code approve}) hoặc từ chối kèm lý do ({@code rejectionReason}).
     */
    public record Decision(boolean approve, String rejectionReason) {
    }

    /**
     * Record DTO trả về mã ID của yêu cầu điều chỉnh chấm công vừa được tạo.
     */
    public record Created(long requestId) {
    }

    private final AttendanceCorrectionRequestService service;

    /**
     * Khởi tạo controller với {@link AttendanceCorrectionRequestService}.
     */
    public AttendanceCorrectionRequestController(AttendanceCorrectionRequestService service) {
        this.service = service;
    }

    /**
     * Chức năng: Gửi mới một yêu cầu điều chỉnh chấm công (POST /api/management/attendance-correction-requests).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản gửi yêu cầu; {@code @RequestBody} nhận {@link Submit}.
     * Xử lý & Kết quả: Gọi {@code service.submit} để lưu yêu cầu và trả về {@link Created} chứa {@code requestId}.
     */
    @PostMapping
    public Created submit(@AuthenticationPrincipal AuthenticatedAccount actor, @RequestBody Submit body) {
        return new Created(service.submit(actor, body.attendanceId(), body.correction()));
    }

    /**
     * Chức năng: Phê duyệt hoặc từ chối yêu cầu điều chỉnh chấm công (POST /api/management/attendance-correction-requests/{id}/decision).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người duyệt; {@code @PathVariable} lấy ID yêu cầu; {@code @RequestBody} nhận {@link Decision}.
     * Xử lý & Kết quả: Gọi {@code service.decide} để cập nhật trạng thái yêu cầu và áp dụng điều chỉnh nếu được duyệt.
     */
    @PostMapping("/{id}/decision")
    public void decide(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id, @RequestBody Decision body) {
        service.decide(actor, id, body.approve(), body.rejectionReason());
    }
}
