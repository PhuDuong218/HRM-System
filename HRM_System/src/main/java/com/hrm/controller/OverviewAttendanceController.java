package com.hrm.controller;

import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.OverviewAttendanceService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import java.time.LocalDate;

/**
 * Controller cung cấp số liệu tổng quan tình hình chấm công nhân sự theo ngày cho màn hình Dashboard quản trị.
 *
 * @RestController đánh dấu bean REST trả về dữ liệu JSON trực tiếp.
 */
@RestController
public class OverviewAttendanceController {
    private final OverviewAttendanceService service;

    /**
     * Khởi tạo controller và tiêm service tổng hợp trạng thái chấm công theo ngày.
     *
     * @param service service truy vấn thống kê chấm công tổng quan
     */
    public OverviewAttendanceController(OverviewAttendanceService service) {
        this.service = service;
    }

    /**
     * Chức năng: GET /api/overview/attendance-status - Thống kê số lượng nhân sự đi làm, vắng mặt, nghỉ phép và thiếu chấm công trong ngày.
     * Đầu vào: @PreAuthorize chỉ cho phép vai trò ADMIN hoặc HR; @AuthenticationPrincipal xác định tài khoản gọi API; @RequestParam date là ngày cần xem (không bắt buộc, mặc định hôm nay).
     * Xử lý & Kết quả: Gọi service.get(actor, date) để tổng hợp theo phạm vi phòng ban quản lý và trả về ResponseEntity kèm CacheControl.noStore() tránh lưu cache cũ.
     */
    @GetMapping("/api/overview/attendance-status")
    @PreAuthorize("hasAnyRole('ADMIN','HR')")
    public ResponseEntity<OverviewAttendanceService.Status> status(@AuthenticationPrincipal AuthenticatedAccount actor, @RequestParam(required = false) LocalDate date) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.get(actor, date));
    }
}
