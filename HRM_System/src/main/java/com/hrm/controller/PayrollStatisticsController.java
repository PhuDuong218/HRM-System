package com.hrm.controller;

import com.hrm.dto.PayrollStatisticsResponse;
import com.hrm.service.PayrollStatisticsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Controller REST cung cấp các API báo cáo và thống kê quỹ lương trong hệ thống.
 * Đường dẫn gốc: {@code /api/reports}. Sử dụng {@code @RestController} để trả dữ liệu dạng JSON.
 */
@RestController
@RequestMapping("/api/reports")
public class PayrollStatisticsController {

    private final PayrollStatisticsService statisticsService;

    /**
     * Khởi tạo controller và tiêm {@link PayrollStatisticsService} phục vụ tổng hợp số liệu lương.
     */
    public PayrollStatisticsController(PayrollStatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    /**
     * Chức năng: Thống kê tổng hợp chi phí lương trong khoảng thời gian chỉ định (GET /api/reports/payroll).
     * Đầu vào & Phân quyền: {@code @PreAuthorize} kiểm tra quyền xem báo cáo theo {@code PayrollStatisticsService.VIEW_AUTHORIZATION};
     * {@code @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)} nhận hai tham số ngày {@code fromDate} và {@code toDate} theo chuẩn ISO (yyyy-MM-dd).
     * Xử lý & Kết quả: Gọi {@code statisticsService.summarize(fromDate, toDate)}, gắn {@code CacheControl.noStore()} để không lưu cache dữ liệu tài chính nhạy cảm.
     */
    @GetMapping("/payroll")
    @PreAuthorize(PayrollStatisticsService.VIEW_AUTHORIZATION)
    public ResponseEntity<PayrollStatisticsResponse> getPayrollStatistics(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(statisticsService.summarize(fromDate, toDate));
    }
}
