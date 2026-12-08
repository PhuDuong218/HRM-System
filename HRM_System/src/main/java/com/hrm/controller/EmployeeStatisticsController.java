
package com.hrm.controller;

import com.hrm.dto.EmployeeStatisticsResponse;
import com.hrm.service.EmployeeStatisticsService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller cung cấp API báo cáo thống kê tổng quan về nhân sự (số lượng, cơ cấu theo trạng thái/phòng ban...).
 * Đường dẫn API gốc: {@code /api/reports}.
 * {@code @RestController} đánh dấu REST API trả về JSON; {@code @RequestMapping("/api/reports")} khai báo tiền tố đường dẫn báo cáo.
 */
@RestController
@RequestMapping("/api/reports")
public class EmployeeStatisticsController {

    private final EmployeeStatisticsService statisticsService;

    /**
     * Khởi tạo controller và tiêm {@link EmployeeStatisticsService} để tổng hợp số liệu nhân sự.
     */
    public EmployeeStatisticsController(EmployeeStatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    /**
     * Chức năng: Lấy dữ liệu thống kê nhân viên cho màn hình báo cáo (GET /api/reports/employees).
     * Đầu vào / Annotation: Không có tham số đầu vào; {@code @PreAuthorize("hasRole('ADMIN') and hasAuthority('REPORT_VIEW')")} yêu cầu tài khoản ADMIN có quyền xem báo cáo.
     * Xử lý & Kết quả: Gọi {@code statisticsService.getEmployeeStatistics()} và trả về {@link EmployeeStatisticsResponse}.
     */
    @GetMapping("/employees")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('REPORT_VIEW')")
    public EmployeeStatisticsResponse getEmployeeStatistics() {
        return statisticsService.getEmployeeStatistics();
    }
}
