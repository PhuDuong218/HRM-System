package com.hrm.controller;

import com.hrm.dto.ScheduleChangeDTOs.Proposal;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.ScheduleChangeRequestService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * API draft; disabled unless existing management API feature flag is enabled.
 */
/**
 * Controller REST tiếp nhận và xử lý phê duyệt yêu cầu thay đổi lịch/ca làm việc.
 * Đường dẫn gốc: /api/management/schedule-change-requests.
 * Annotation: @RestController (API trả JSON), @RequestMapping,
 * @ConditionalOnProperty (chỉ kích hoạt controller khi cấu hình hrm.task.api-enabled=true).
 */
@RestController
@RequestMapping("/api/management/schedule-change-requests")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true")
public class ScheduleChangeRequestController {
    /**
     * DTO record chứa kết quả quyết định phê duyệt yêu cầu đổi lịch (approve: đồng ý/từ chối, rejectionReason: lý do nếu từ chối).
     */
    public record Decision(boolean approve, String rejectionReason) {
    }

    /**
     * DTO record trả về mã định danh (requestId) của yêu cầu đổi lịch vừa được khởi tạo.
     */
    public record Created(long requestId) {
    }

    private final ScheduleChangeRequestService service;

    /**
     * Khởi tạo controller với service xử lý nghiệp vụ yêu cầu đổi lịch làm việc.
     */
    public ScheduleChangeRequestController(ScheduleChangeRequestService service) {
        this.service = service;
    }

    /**
     * Chức năng: Gửi đề xuất/yêu cầu thay đổi lịch làm việc mới (POST /api/management/schedule-change-requests).
     * Đầu vào: @AuthenticationPrincipal actor (tài khoản người gửi yêu cầu), @RequestBody Proposal body.
     * Xử lý & Kết quả: Gọi service.submit và trả về record Created chứa requestId vừa tạo.
     */
    @PostMapping
    public Created submit(@AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestBody Proposal body) {
        return new Created(service.submit(actor, body));
    }

    /**
     * Chức năng: Phê duyệt hoặc từ chối yêu cầu đổi lịch làm việc (POST /api/management/schedule-change-requests/{id}/decision).
     * Đầu vào: @AuthenticationPrincipal actor (người duyệt), @PathVariable id (mã yêu cầu), @RequestBody Decision decision.
     * Xử lý & Kết quả: Gọi service.decide với cờ approve và lý do từ chối (nếu có).
     */
    @PostMapping("/{id}/decision")
    public void decide(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id, @RequestBody Decision decision) {
        service.decide(actor, id, decision.approve(), decision.rejectionReason());
    }
}
