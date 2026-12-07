package com.hrm.controller;

import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.OverviewTrendsService;
import java.util.List;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller cung cấp dữ liệu xu hướng biến động nhân sự và chuyên cần trong 6 tháng gần nhất cho biểu đồ Dashboard.
 *
 * @RestController đánh dấu bean REST trả về dữ liệu JSON trực tiếp.
 */
@RestController
public class OverviewTrendsController {
    private final OverviewTrendsService service;

    /**
     * Khởi tạo controller và tiêm service tổng hợp xu hướng theo tháng.
     *
     * @param service service truy vấn dữ liệu xu hướng 6 tháng
     */
    public OverviewTrendsController(OverviewTrendsService service) {
        this.service = service;
    }

    /**
     * Chức năng: GET /api/overview/trends - Lấy số liệu thống kê theo từng tháng gồm lượt OT đã xác nhận, đi muộn, tuyển mới và nghỉ việc trong 6 tháng.
     * Đầu vào: @PreAuthorize giới hạn quyền cho ADMIN hoặc HR; @AuthenticationPrincipal tài khoản gọi API; @RequestParam date là ngày mốc thống kê (tùy chọn, mặc định ngày hiện tại).
     * Xử lý & Kết quả: Gọi service.get(actor, date) lọc theo phạm vi phòng ban quản lý và trả về danh sách Month kèm CacheControl.noStore() để không lưu cache.
     */
    @GetMapping("/api/overview/trends")
    @PreAuthorize("hasAnyRole('ADMIN','HR')")
    public ResponseEntity<List<OverviewTrendsService.Month>> trends(
            @AuthenticationPrincipal AuthenticatedAccount actor, @RequestParam(required = false) LocalDate date) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.get(actor, date));
    }
}
