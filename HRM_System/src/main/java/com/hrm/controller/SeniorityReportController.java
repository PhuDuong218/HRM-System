package com.hrm.controller;
import com.hrm.service.SeniorityReportService;
import java.security.Principal;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.*;

/**
 * Controller cung cấp API báo cáo thâm niên công tác của nhân viên tại /api/reports/seniority.
 * Đánh dấu @RestController để tự động trả về dữ liệu JSON.
 */
@RestController
@RequestMapping("/api/reports/seniority")
public class SeniorityReportController {
    private final SeniorityReportService service;
    /**
     * Chức năng: Khởi tạo controller báo cáo thâm niên với service xử lý nghiệp vụ tương ứng.
     */
    public SeniorityReportController(SeniorityReportService service){this.service=service;}
    /**
     * Chức năng: GET /api/reports/seniority — Lấy báo cáo thâm niên nhân viên có lọc và phân trang.
     * Đầu vào: @RequestParam asOf (ngày mốc tính thâm niên, tùy chọn), keyword (từ khóa tìm kiếm), page, size; Principal p (người dùng hiện tại).
     * Xử lý & Kết quả: Gọi service.report(...) để tính toán và trả về đối tượng SeniorityReportService.Report.
     */
    @GetMapping
    public SeniorityReportService.Report report(@RequestParam(required=false) LocalDate asOf,@RequestParam(defaultValue="") String keyword,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size,Principal p){
        return service.report(asOf,keyword,page,size,p);
    }
}
