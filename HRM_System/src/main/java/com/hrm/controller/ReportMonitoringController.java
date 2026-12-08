package com.hrm.controller;

import com.hrm.dto.EmployeeStatisticsResponse;
import com.hrm.dto.PageResponse;
import com.hrm.dto.PayrollStatisticsResponse;
import com.hrm.dto.WorkStatisticsResponse;
import com.hrm.service.PayrollStatisticsService;
import com.hrm.service.ReportDepartmentService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller REST phục vụ màn hình giám sát và thống kê báo cáo chuyên sâu theo phòng ban
 * (nhân sự, biến động nhân sự, hợp đồng, chấm công/tăng ca/nghỉ phép và chi tiết bảng lương).
 * Đường dẫn gốc: /api/reports/monitor.
 * Annotation: @RestController (API trả JSON), @RequestMapping("/api/reports/monitor"),
 * @PreAuthorize("hasRole('ADMIN') and hasAuthority('REPORT_VIEW')") (yêu cầu vai trò ADMIN và quyền REPORT_VIEW).
 */
@RestController
@RequestMapping("/api/reports/monitor")
@PreAuthorize("hasRole('ADMIN') and hasAuthority('REPORT_VIEW')")
public class ReportMonitoringController {
    private final ReportDepartmentService reports;
    /**
     * Khởi tạo controller với service thống kê báo cáo theo phòng ban.
     */
    public ReportMonitoringController(ReportDepartmentService reports){this.reports=reports;}
    /**
     * Chức năng: Lấy danh sách phòng ban phục vụ bộ lọc giám sát báo cáo (GET /api/reports/monitor/departments).
     * Xử lý & Kết quả: Gọi reports.departments và trả về List<ReportDepartmentService.Department>.
     */
    @GetMapping("/departments") public List<ReportDepartmentService.Department> departments(){return reports.departments();}
    /**
     * Chức năng: Thống kê tổng quan nhân sự theo phòng ban (GET /api/reports/monitor/employees).
     * Đầu vào: @RequestParam long departmentId.
     * Xử lý & Kết quả: Gọi reports.employees(departmentId) và trả về EmployeeStatisticsResponse.
     */
    @GetMapping("/employees") public EmployeeStatisticsResponse employees(@RequestParam long departmentId){return reports.employees(departmentId);}
    /**
     * Chức năng: Lấy danh sách nhân viên chi tiết khi drill-down theo nhóm thống kê (GET /api/reports/monitor/employees/details).
     * Đầu vào: @RequestParam groupBy, groupId, groupCode, departmentId (tùy chọn lọc), page (mặc định 0), size (mặc định 10).
     * Xử lý & Kết quả: Gọi reports.employeeDetails và trả về PageResponse<ReportDepartmentService.EmployeeDetail>.
     */
    @GetMapping("/employees/details")
    public PageResponse<ReportDepartmentService.EmployeeDetail> employeeDetails(
        @RequestParam String groupBy, @RequestParam(required=false) Long groupId,
        @RequestParam(required=false) String groupCode, @RequestParam(required=false) Long departmentId,
        @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="10") int size) {
        return reports.employeeDetails(groupBy,groupId,groupCode,departmentId,page,size);
    }
    /**
     * Chức năng: Lấy danh sách nhân viên thuộc một kỳ/đợt lương có phân trang (GET /api/reports/monitor/payroll/{batchId}/employees).
     * Đầu vào: @PreAuthorize(PayrollStatisticsService.VIEW_AUTHORIZATION) yêu cầu quyền xem thống kê lương;
     * @PathVariable batchId; @RequestParam fromDate, toDate (ISO DATE), departmentId (tùy chọn), page, size.
     * Xử lý & Kết quả: Gọi reports.payrollEmployees và trả về ResponseEntity kèm Cache-Control: no-store bảo mật dữ liệu lương.
     */
    @GetMapping("/payroll/{batchId}/employees") @PreAuthorize(PayrollStatisticsService.VIEW_AUTHORIZATION)
    public ResponseEntity<PageResponse<ReportDepartmentService.PayrollEmployee>> payrollEmployees(
        @PathVariable long batchId,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate toDate,
        @RequestParam(required=false) Long departmentId,
        @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="10") int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(reports.payrollEmployees(fromDate,toDate,batchId,departmentId,page,size));
    }
    /**
     * Chức năng: Xem chi tiết các khoản lương (dòng lương) của một nhân viên trong đợt lương (GET /api/reports/monitor/payroll/{batchId}/employees/{detailId}/lines).
     * Đầu vào: @PreAuthorize(PayrollStatisticsService.VIEW_AUTHORIZATION); @PathVariable batchId, detailId; @RequestParam fromDate, toDate, departmentId.
     * Xử lý & Kết quả: Gọi reports.payrollLines và trả về ResponseEntity<List<PayrollLine>> với Cache-Control: no-store.
     */
    @GetMapping("/payroll/{batchId}/employees/{detailId}/lines") @PreAuthorize(PayrollStatisticsService.VIEW_AUTHORIZATION)
    public ResponseEntity<List<ReportDepartmentService.PayrollLine>> payrollLines(
        @PathVariable long batchId, @PathVariable long detailId,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate toDate,
        @RequestParam(required=false) Long departmentId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(reports.payrollLines(fromDate,toDate,batchId,detailId,departmentId));
    }
    /**
     * Chức năng: Thống kê biến động nhân sự (tuyển mới, điều chuyển, nghỉ việc) theo thời gian (GET /api/reports/monitor/movements).
     * Đầu vào: @RequestParam fromDate, toDate (ISO DATE) và departmentId (tùy chọn).
     * Xử lý & Kết quả: Gọi reports.movements và trả về List<ReportDepartmentService.Movement>.
     */
    @GetMapping("/movements") public List<ReportDepartmentService.Movement> movements(
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate toDate,
        @RequestParam(required=false) Long departmentId){return reports.movements(fromDate,toDate,departmentId);}
    /**
     * Chức năng: Lấy danh sách chi tiết hợp đồng lao động theo phân loại báo cáo (GET /api/reports/monitor/contracts).
     * Đầu vào: @RequestParam fromDate, toDate, reportDate, expiringWithinDays (mặc định 30 ngày), departmentId, kind, page, size.
     * Xử lý & Kết quả: Gọi reports.contracts và trả về PageResponse<ReportDepartmentService.ContractDetail>.
     */
    @GetMapping("/contracts") public PageResponse<ReportDepartmentService.ContractDetail> contracts(
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate toDate,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate reportDate,
        @RequestParam(defaultValue="30") int expiringWithinDays,@RequestParam(required=false) Long departmentId,
        @RequestParam String kind,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size){
        return reports.contracts(fromDate,toDate,reportDate,expiringWithinDays,departmentId,kind,page,size);}
    /**
     * Chức năng: Thống kê tình hình chấm công, tăng ca, nghỉ phép theo phòng ban (GET /api/reports/monitor/work).
     * Đầu vào: @RequestParam fromDate, toDate (ISO DATE) và departmentId.
     * Xử lý & Kết quả: Gọi reports.work và trả về WorkStatisticsResponse.
     */
    @GetMapping("/work") public WorkStatisticsResponse work(
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate toDate,
        @RequestParam long departmentId){return reports.work(fromDate,toDate,departmentId);}
    /**
     * Chức năng: Thống kê tổng hợp quỹ lương theo phòng ban (GET /api/reports/monitor/payroll).
     * Đầu vào: @PreAuthorize(PayrollStatisticsService.VIEW_AUTHORIZATION); @RequestParam fromDate, toDate, departmentId.
     * Xử lý & Kết quả: Gọi reports.payroll và trả về ResponseEntity<PayrollStatisticsResponse> kèm Cache-Control: no-store.
     */
    @GetMapping("/payroll") @PreAuthorize(PayrollStatisticsService.VIEW_AUTHORIZATION)
    public ResponseEntity<PayrollStatisticsResponse> payroll(
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate toDate,
        @RequestParam long departmentId){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(reports.payroll(fromDate,toDate,departmentId));}
}
