package com.hrm.controller;

import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.OvertimeRequestWorkflowService;
import com.hrm.service.OvertimeRequestWorkflowService.Window;
import com.hrm.service.OvertimeRequestWorkflowService.DecisionWindow;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller xử lý các quy trình yêu cầu phát sinh trên đơn OT đã duyệt: xin hủy OT hai bước và xin công nhận OT vượt khung giờ.
 * Đường dẫn API gốc: /api/overtime/workflows.
 *
 * @RestController khai báo REST controller trả về JSON.
 * @RequestMapping("/api/overtime/workflows") định nghĩa đường dẫn gốc cho các endpoint quy trình OT.
 * @ConditionalOnProperty chỉ kích hoạt khi cấu hình hrm.task.api-enabled=true.
 */
@RestController
@RequestMapping("/api/overtime/workflows")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true", matchIfMissing = false)
public class OvertimeWorkflowController {
    private final OvertimeRequestWorkflowService service;

    /**
     * Khởi tạo controller và tiêm service xử lý quy trình yêu cầu hủy OT và OT vượt giờ.
     *
     * @param service service điều phối nghiệp vụ quy trình OT
     */
    public OvertimeWorkflowController(OvertimeRequestWorkflowService service) {
        this.service = service;
    }

    /**
     * DTO nhận lý do gửi yêu cầu hủy đơn OT; annotation @NotBlank bắt buộc lý do không được để trống.
     */
    public record Reason(@NotBlank String reason) {
    }

    /**
     * DTO gửi yêu cầu công nhận OT vượt giờ gồm lý do (@NotBlank) và danh sách khung giờ đề xuất (@NotNull).
     */
    public record OverflowSubmission(@NotBlank String reason, @NotNull List<Window> windows) {
    }

    /**
     * DTO phê duyệt hoặc từ chối yêu cầu quy trình OT: cờ approve, lý do từ chối và các khoảng giờ được chấp nhận (khi duyệt OT vượt).
     */
    public record Decision(boolean approve, String rejectionReason, List<DecisionWindow> accepted) {
    }

    /**
     * Chức năng: POST /api/overtime/workflows/ot/{id}/cancel-request - Nhân viên gửi yêu cầu hủy đơn OT đã duyệt trước thời điểm bắt đầu.
     * Đầu vào: @AuthenticationPrincipal tài khoản chủ đơn; @PathVariable id là mã đơn OT; @Valid @RequestBody r chứa lý do xin hủy.
     * Xử lý & Kết quả: Gọi service.requestCancellation(...) tạo bản ghi yêu cầu loại HUY_OT và trả về requestId vừa tạo.
     */
    @PostMapping("/ot/{id}/cancel-request")
    public long cancel(@AuthenticationPrincipal AuthenticatedAccount a, @PathVariable long id,
            @Valid @RequestBody Reason r) {
        return service.requestCancellation(a, id, r.reason());
    }

    /**
     * Chức năng: POST /api/overtime/workflows/ot/{id}/overflow-request - Nhân viên xin công nhận phần giờ OT làm vượt ngoài khung đã duyệt.
     * Đầu vào: @AuthenticationPrincipal tài khoản chủ đơn; @PathVariable id là mã đơn OT; @Valid @RequestBody r gồm lý do và các khung giờ vượt.
     * Xử lý & Kết quả: Gọi service.requestOverflow(...) kiểm tra điều kiện thực tế, lưu yêu cầu loại OT_VUOT và trả về requestId.
     */
    @PostMapping("/ot/{id}/overflow-request")
    public long overflow(@AuthenticationPrincipal AuthenticatedAccount a, @PathVariable long id,
            @Valid @RequestBody OverflowSubmission r) {
        return service.requestOverflow(a, id, r.reason(), r.windows());
    }

    /**
     * Chức năng: GET /api/overtime/workflows/requests/{requestId}/intervals - Lấy danh sách các khoảng thời gian OT vượt giờ gắn với một yêu cầu.
     * Đầu vào: @AuthenticationPrincipal tài khoản có quyền xem hoặc chủ yêu cầu; @PathVariable requestId là mã yêu cầu quy trình.
     * Xử lý & Kết quả: Gọi service.intervals(...) trả về danh sách Map chứa khung giờ đề xuất và khung giờ đã duyệt.
     */
    @GetMapping("/requests/{requestId}/intervals")
    public List<Map<String, Object>> intervals(@AuthenticationPrincipal AuthenticatedAccount a,
            @PathVariable long requestId) {
        return service.intervals(a, requestId);
    }

    /**
     * Chức năng: POST /api/overtime/workflows/requests/{requestId}/decision - Người quản lý duyệt hoặc từ chối yêu cầu hủy OT / OT vượt giờ.
     * Đầu vào: @AuthenticationPrincipal tài khoản người duyệt; @PathVariable requestId là mã yêu cầu; @RequestBody d chứa quyết định và khoảng giờ duyệt.
     * Xử lý & Kết quả: Gọi service.decide(...) để cập nhật trạng thái yêu cầu và đồng bộ trạng thái đơn OT cha trong cùng giao dịch.
     */
    @PostMapping("/requests/{requestId}/decision")
    public void decide(@AuthenticationPrincipal AuthenticatedAccount a, @PathVariable long requestId,
            @RequestBody Decision d) {
        service.decide(a, requestId, d.approve(), d.rejectionReason(), d.accepted());
    }
}
