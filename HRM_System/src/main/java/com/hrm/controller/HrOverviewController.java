package com.hrm.controller;

import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.HrOverviewService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller cung cấp số liệu tổng quan báo cáo dành cho bộ phận HR (đường dẫn gốc: /api/overview).
 * @RestController đánh dấu REST API trả JSON; @RequestMapping định tuyến nhóm endpoint tổng quan.
 */
@RestController
@RequestMapping("/api/overview")
public class HrOverviewController {
    private final HrOverviewService service;

    /**
     * Khởi tạo controller với HrOverviewService tổng hợp thống kê nhân sự, hợp đồng và chấm công.
     */
    public HrOverviewController(HrOverviewService service) { this.service = service; }

    /**
     * Chức năng: GET /api/overview/hr - Lấy báo cáo tổng quan nhân sự, hợp đồng và công việc trong tháng hiện tại theo phạm vi HR.
     * Đầu vào: @AuthenticationPrincipal AuthenticatedAccount actor; @PreAuthorize yêu cầu vai trò HR.
     * Xử lý & Kết quả: Gọi service.get(actor) và trả về đối tượng Overview.
     */
    @GetMapping("/hr")
    @PreAuthorize("hasRole('HR')")
    public HrOverviewService.Overview overview(@AuthenticationPrincipal AuthenticatedAccount actor) {
        return service.get(actor);
    }
}
