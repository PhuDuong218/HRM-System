package com.hrm.controller;

import com.hrm.dto.ReportExportFile;
import com.hrm.service.PayrollStatisticsService;
import com.hrm.service.ReportExportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Controller REST phụ trách xuất các báo cáo thống kê HRM ra file Excel (.xlsx).
 * Đường dẫn gốc: /api/reports.
 * Annotation: @RestController (API trả dữ liệu nhị phân file tải về), @RequestMapping("/api/reports").
 */
@RestController
@RequestMapping("/api/reports")
public class ReportExportController {

    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ReportExportService exports;

    /**
     * Khởi tạo controller với service tổng hợp và xuất file báo cáo Excel.
     */
    public ReportExportController(ReportExportService exports) {
        this.exports = exports;
    }

    /**
     * Chức năng: Xuất danh sách nhân sự toàn công ty ra file Excel (GET /api/reports/employees/export).
     * Đầu vào / Bảo mật: @PreAuthorize kiểm tra quyền xem báo cáo chung (ReportExportService.VIEW_AUTHORIZATION).
     * Xử lý & Kết quả: Gọi exports.exportEmployees và đóng gói thành ResponseEntity<byte[]> tải file .xlsx.
     */
    @GetMapping("/employees/export")
    @PreAuthorize(ReportExportService.VIEW_AUTHORIZATION)
    public ResponseEntity<byte[]> exportEmployees() {
        return download(exports.exportEmployees());
    }

    /**
     * Chức năng: Xuất báo cáo giám sát nhân sự theo khoảng thời gian (GET /api/reports/monitor/employees/export).
     * Đầu vào: @PreAuthorize(VIEW_AUTHORIZATION); @RequestParam fromDate, toDate (định dạng ISO DATE) và departmentId (tùy chọn).
     * Xử lý & Kết quả: Gọi exports.exportEmployeeMonitoring và trả về file .xlsx để tải về.
     */
    @GetMapping(value="/monitor/employees/export")
    @PreAuthorize(ReportExportService.VIEW_AUTHORIZATION)
    public ResponseEntity<byte[]> exportEmployeeMonitoring(
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required=false) Long departmentId) {
        return download(exports.exportEmployeeMonitoring(fromDate,toDate,departmentId));
    }

    /**
     * Chức năng: Xuất báo cáo hợp đồng lao động và hợp đồng sắp hết hạn (GET /api/reports/contracts/export).
     * Đầu vào: @PreAuthorize(VIEW_AUTHORIZATION); @RequestParam fromDate, toDate, reportDate (tùy chọn), expiringWithinDays (mặc định 30 ngày), departmentId (tùy chọn).
     * Xử lý & Kết quả: Gọi exports.exportContracts và trả về file .xlsx.
     */
    @GetMapping("/contracts/export")
    @PreAuthorize(ReportExportService.VIEW_AUTHORIZATION)
    public ResponseEntity<byte[]> exportContracts(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate reportDate,
            @RequestParam(defaultValue = "30") int expiringWithinDays,
            @RequestParam(required = false) Long departmentId) {
        return download(exports.exportContracts(fromDate, toDate, reportDate, expiringWithinDays, departmentId));
    }

    /**
     * Chức năng: Xuất báo cáo thống kê công việc/chấm công/tăng ca/nghỉ phép toàn công ty (GET /api/reports/work/export).
     * Đầu vào: @PreAuthorize(VIEW_AUTHORIZATION); @RequestParam fromDate, toDate (ISO DATE).
     * Xử lý & Kết quả: Gọi exports.exportWork và trả về file .xlsx.
     */
    @GetMapping("/work/export")
    @PreAuthorize(ReportExportService.VIEW_AUTHORIZATION)
    public ResponseEntity<byte[]> exportWork(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return download(exports.exportWork(fromDate, toDate));
    }

    /**
     * Chức năng: Xuất báo cáo thống kê công việc theo phòng ban (GET /api/reports/monitor/work/export).
     * Đầu vào: @PreAuthorize(VIEW_AUTHORIZATION); @RequestParam fromDate, toDate, departmentId.
     * Xử lý & Kết quả: Gọi exports.exportWorkForDepartment và trả về file .xlsx.
     */
    @GetMapping("/monitor/work/export")
    @PreAuthorize(ReportExportService.VIEW_AUTHORIZATION)
    public ResponseEntity<byte[]> exportWorkForDepartment(
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam long departmentId) {
        return download(exports.exportWorkForDepartment(fromDate,toDate,departmentId));
    }

    /**
     * Chức năng: Xuất báo cáo bảng lương toàn công ty ra Excel (GET /api/reports/payroll/export).
     * Đầu vào: @PreAuthorize(PayrollStatisticsService.VIEW_AUTHORIZATION) yêu cầu quyền xem thống kê lương; @RequestParam fromDate, toDate.
     * Xử lý & Kết quả: Gọi exports.exportPayroll và trả về file .xlsx.
     */
    @GetMapping("/payroll/export")
    @PreAuthorize(PayrollStatisticsService.VIEW_AUTHORIZATION)
    public ResponseEntity<byte[]> exportPayroll(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return download(exports.exportPayroll(fromDate, toDate));
    }

    /**
     * Chức năng: Xuất báo cáo bảng lương theo phòng ban ra Excel (GET /api/reports/monitor/payroll/export).
     * Đầu vào: @PreAuthorize(PayrollStatisticsService.VIEW_AUTHORIZATION); @RequestParam fromDate, toDate, departmentId.
     * Xử lý & Kết quả: Gọi exports.exportPayrollForDepartment và trả về file .xlsx.
     */
    @GetMapping("/monitor/payroll/export")
    @PreAuthorize(PayrollStatisticsService.VIEW_AUTHORIZATION)
    public ResponseEntity<byte[]> exportPayrollForDepartment(
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam long departmentId) {
        return download(exports.exportPayrollForDepartment(fromDate,toDate,departmentId));
    }

    /**
     * Chức năng: Hàm hỗ trợ nội bộ đóng gói dữ liệu nhị phân thành HTTP Response để trình duyệt tải file Excel.
     * Đầu vào: ReportExportFile file chứa tên file và mảng byte nội dung.
     * Xử lý & Kết quả: Thiết lập header Content-Type, Content-Disposition (attachment), bảo mật cache và trả về ResponseEntity<byte[]>.
     */
    private ResponseEntity<byte[]> download(ReportExportFile file) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(XLSX);
        headers.setContentDisposition(ContentDisposition.attachment().filename(file.fileName()).build());
        // Chặn lưu cache phía trình duyệt/proxy và chống đoán sai MIME type đối với dữ liệu báo cáo nhạy cảm
        headers.setCacheControl(CacheControl.noStore());
        headers.setContentLength(file.content().length);
        headers.set("X-Content-Type-Options", "nosniff");
        return ResponseEntity.ok().headers(headers).body(file.content());
    }
}
