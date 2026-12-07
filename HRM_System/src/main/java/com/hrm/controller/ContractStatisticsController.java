
package com.hrm.controller;

import com.hrm.dto.ContractStatisticsResponse;
import com.hrm.service.ContractStatisticsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Controller cung cấp API báo cáo thống kê tình hình hợp đồng lao động theo kỳ và phòng ban.
 * Đường dẫn API gốc: {@code /api/reports}.
 * {@code @RestController}: trả dữ liệu JSON trực tiếp; {@code @RequestMapping}: khai báo tiền tố đường dẫn chung.
 */
@RestController
@RequestMapping("/api/reports")
public class ContractStatisticsController {

    private final ContractStatisticsService statisticsService;

    /** Khởi tạo controller với service tổng hợp số liệu thống kê hợp đồng. */
    public ContractStatisticsController(ContractStatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    /**
     * Chức năng: Thống kê hợp đồng trong khoảng thời gian và đếm hợp đồng sắp hết hạn (GET /api/reports/contracts).
     * Đầu vào: {@code @PreAuthorize} yêu cầu vai trò ADMIN kèm quyền {@code REPORT_VIEW};
     * {@code @RequestParam} fromDate, toDate (ngày ISO), reportDate (tùy chọn), expiringWithinDays (mặc định 30 ngày), departmentId (tùy chọn).
     * Xử lý & Kết quả: Gọi {@code ContractStatisticsService.summarize} và trả về {@code ContractStatisticsResponse}.
     */
    @GetMapping("/contracts")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('REPORT_VIEW')")
    public ContractStatisticsResponse getContractStatistics(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate reportDate,
            @RequestParam(defaultValue = "30") int expiringWithinDays,
            @RequestParam(required = false) Long departmentId) {

        // Nếu không truyền ngày chốt báo cáo thì mặc định lấy ngày hiện tại
        LocalDate evaluatedAt = reportDate == null ? LocalDate.now() : reportDate;

        return statisticsService.summarize(
                fromDate, toDate, evaluatedAt, expiringWithinDays, departmentId);
    }
}
