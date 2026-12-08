package com.hrm.controller;

import com.hrm.dto.PageResponse;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.WorkflowRequestQueryService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller tra cứu các yêu cầu quy trình (nghỉ phép, tăng ca, đổi lịch...) dành cho quản lý tại /api/management/workflow-requests.
 * Annotation @ConditionalOnProperty chỉ kích hoạt controller khi cấu hình hrm.task.api-enabled=true.
 */
@RestController
@RequestMapping("/api/management/workflow-requests")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true", matchIfMissing = false)
public class WorkflowRequestQueryController {
    private final WorkflowRequestQueryService queries;

    /**
     * Chức năng: Khởi tạo controller tra cứu yêu cầu quy trình.
     * Đầu vào: WorkflowRequestQueryService queries xử lý logic truy vấn và kiểm tra phạm vi quyền.
     */
    public WorkflowRequestQueryController(WorkflowRequestQueryService queries) {
        this.queries = queries;
    }

    /**
     * Chức năng: GET /api/management/workflow-requests — Lấy danh sách yêu cầu quy trình có lọc và phân trang.
     * Đầu vào: @AuthenticationPrincipal actor; @RequestParam type (loại đơn), status, employeeId (tùy chọn), page (mặc định 0), size (mặc định 10).
     * Xử lý & Kết quả: Gọi queries.list(...) và trả về PageResponse<RequestSummary>.
     */
    @GetMapping
    public PageResponse<WorkflowRequestQueryService.RequestSummary> list(
            @AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return queries.list(actor, type, status, employeeId, page, size);
    }

    /**
     * Chức năng: GET /api/management/workflow-requests/{id} — Lấy thông tin tóm tắt của một yêu cầu quy trình theo ID.
     * Đầu vào: @AuthenticationPrincipal actor; @RequestParam String type (loại đơn); @PathVariable long id (mã yêu cầu).
     * Xử lý & Kết quả: Gọi queries.get(actor, type, id) và trả về đối tượng RequestSummary.
     */
    @GetMapping("/{id}")
    public WorkflowRequestQueryService.RequestSummary get(
            @AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam String type, @PathVariable long id) {
        return queries.get(actor, type, id);
    }
}
