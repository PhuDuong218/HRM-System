
package com.hrm.controller;

import com.hrm.dto.WorkStatisticsResponse;
import com.hrm.service.WorkStatisticsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Controller cung cấp các API báo cáo và thống kê dữ liệu công làm việc của nhân sự.
 * Đường dẫn API gốc: {@code /api/reports} ({@code @RestController}, {@code @RequestMapping}).
 */
@RestController
@RequestMapping("/api/reports")
public class WorkStatisticsController {

    private final WorkStatisticsService statisticsService;

    /**
     * Hàm khởi tạo controller với service tổng hợp số liệu thống kê công làm việc.
     *
     * @param statisticsService Service tính toán và tổng hợp báo cáo công theo khoảng thời gian.
     */
    public WorkStatisticsController(WorkStatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    /**
     * Chức năng: {@code GET /api/reports/work} — Lấy báo cáo tổng hợp thống kê công làm việc trong khoảng ngày chỉ định.
     * Đầu vào: {@code @PreAuthorize} yêu cầu tài khoản có vai trò {@code ADMIN} và quyền {@code REPORT_VIEW};
     * {@code @RequestParam} kết hợp {@code @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)} nhận hai tham số ngày {@code fromDate}, {@code toDate} (định dạng {@code yyyy-MM-dd}).
     * Xử lý & Kết quả: Gọi {@code statisticsService.summarize(fromDate, toDate)} và trả về {@link WorkStatisticsResponse}.
     */
    @GetMapping("/work")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('REPORT_VIEW')")
    public WorkStatisticsResponse getWorkStatistics(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,

            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {

        return statisticsService.summarize(fromDate, toDate);
    }
}
