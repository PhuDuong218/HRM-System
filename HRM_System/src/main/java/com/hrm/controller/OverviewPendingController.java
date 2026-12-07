package com.hrm.controller;

import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.OverviewPendingService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller thống kê số lượng hồ sơ và yêu cầu đang chờ duyệt/xử lý trên Dashboard tổng quan.
 * Đường dẫn API gốc: /api/overview.
 *
 * @RestController đánh dấu REST controller trả về JSON.
 * @RequestMapping("/api/overview") định nghĩa tiền tố URL chung cho nhóm API tổng quan.
 */
@RestController
@RequestMapping("/api/overview")
public class OverviewPendingController {
    private final OverviewPendingService service;
    // Tiêm OverviewPendingService để tổng hợp số lượng yêu cầu tồn đọng từ chấm công, nghỉ phép và OT.
    public OverviewPendingController(OverviewPendingService service){this.service=service;}
    /**
     * Chức năng: GET /api/overview/pending - Lấy số lượng yêu cầu đang chờ xử lý ở các phân hệ (chấm công, nghỉ phép, duyệt OT, xác nhận công OT).
     * Đầu vào: @PreAuthorize chỉ cho phép ADMIN hoặc HR truy cập; @AuthenticationPrincipal xác định tài khoản hiện tại.
     * Xử lý & Kết quả: Gọi service.get(actor) để thu thập số lượng và trạng thái từng mục, trả về ResponseEntity với CacheControl.noStore() đảm bảo số liệu thời gian thực.
     */
    @GetMapping("/pending")
    @PreAuthorize("hasAnyRole('ADMIN','HR')")
    public ResponseEntity<OverviewPendingService.Pending> pending(@AuthenticationPrincipal AuthenticatedAccount actor) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.get(actor));
    }
}
