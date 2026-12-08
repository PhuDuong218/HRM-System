package com.hrm.service;

import com.hrm.dto.ContractStatisticsResponse;
import com.hrm.dto.EmployeeStatisticsResponse;
import com.hrm.dto.PayrollStatisticsResponse;
import com.hrm.dto.ReportExportFile;
import com.hrm.dto.WorkStatisticsResponse;
import com.hrm.export.ReportExcelWriter;
import com.hrm.model.AuditLog;
import com.hrm.repository.AuditLogRepository;
import com.hrm.security.AuthenticatedAccount;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Service điều phối xuất các báo cáo thống kê ra tệp Excel (.xlsx) và ghi nhật ký kiểm toán (AuditLog).
 * Đánh dấu @Service và @Transactional để đảm bảo việc ghi AuditLog hoàn tất trong giao dịch trước khi trả file.
 */
@Service
@Transactional
public class ReportExportService {

    public static final String VIEW_AUTHORIZATION = "hasRole('ADMIN') and hasAuthority('REPORT_VIEW')";

    private final EmployeeStatisticsService employeeStatistics;
    private final ContractStatisticsService contractStatistics;
    private final WorkStatisticsService workStatistics;
    private final PayrollStatisticsService payrollStatistics;
    private final ReportExcelWriter excelWriter;
    private final AuditLogRepository auditLogs;
    @org.springframework.beans.factory.annotation.Autowired private ReportDepartmentService departmentReports;

    /**
     * Chức năng: Khởi tạo ReportExportService với các service thống kê, trình xuất Excel và repository nhật ký kiểm toán.
     * Đầu vào: Các bean thống kê nhân sự/hợp đồng/chấm công/lương, ReportExcelWriter và AuditLogRepository.
     * Xử lý & Kết quả: Gán các dependency để phục vụ xuất báo cáo.
     */
    public ReportExportService(
            EmployeeStatisticsService employeeStatistics,
            ContractStatisticsService contractStatistics,
            WorkStatisticsService workStatistics,
            PayrollStatisticsService payrollStatistics,
            ReportExcelWriter excelWriter,
            AuditLogRepository auditLogs) {
        this.employeeStatistics = employeeStatistics;
        this.contractStatistics = contractStatistics;
        this.workStatistics = workStatistics;
        this.payrollStatistics = payrollStatistics;
        this.excelWriter = excelWriter;
        this.auditLogs = auditLogs;
    }

    /**
     * Chức năng: Xuất báo cáo thống kê nhân sự toàn công ty ra tệp Excel.
     * Đầu vào / Annotation: @PreAuthorize(VIEW_AUTHORIZATION) yêu cầu quyền ADMIN và AUTHORITY REPORT_VIEW.
     * Xử lý & Kết quả: Lấy dữ liệu từ EmployeeStatisticsService, dựng file Excel, ghi AuditLog và trả về ReportExportFile.
     */
    @PreAuthorize(VIEW_AUTHORIZATION)
    public ReportExportFile exportEmployees() {
        AuthenticatedAccount actor = currentActor();
        EmployeeStatisticsResponse report = employeeStatistics.getEmployeeStatistics();
        return completeExport(actor, "employees-report.xlsx", excelWriter.employees(report, "HR".equals(actor.roleCode())),
                "EMPLOYEES", "employees", "filters=none");
    }

    /**
     * Chức năng: Xuất báo cáo theo dõi biến động nhân sự theo khoảng thời gian và phòng ban tùy chọn.
     * Đầu vào / Annotation: @PreAuthorize(VIEW_AUTHORIZATION); fromDate, toDate, departmentId (null = toàn công ty).
     * Xử lý & Kết quả: Lấy dữ liệu biến động và thống kê nhân sự qua ReportDepartmentService/EmployeeStatisticsService, xuất Excel và lưu AuditLog.
     */
    @PreAuthorize(VIEW_AUTHORIZATION)
    public ReportExportFile exportEmployeeMonitoring(LocalDate fromDate,LocalDate toDate,Long departmentId) {
        var actor=currentActor(); var movements=departmentReports.movements(fromDate,toDate,departmentId);
        var report=departmentId==null?employeeStatistics.getEmployeeStatistics():departmentReports.employees(departmentId);
        return completeExport(actor,"employees-report.xlsx",excelWriter.employees(report,false,departmentId,fromDate,toDate,movements),"EMPLOYEES","employees",periodFilters(fromDate,toDate)+"; departmentId="+(departmentId==null?"ALL":departmentId));
    }

    /**
     * Chức năng: Xuất báo cáo thống kê hợp đồng lao động (hiệu lực, sắp hết hạn, đã hết hạn) ra tệp Excel.
     * Đầu vào / Annotation: @PreAuthorize(VIEW_AUTHORIZATION); fromDate, toDate, reportDate (mặc định hôm nay), expiringWithinDays, departmentId.
     * Xử lý & Kết quả: Gọi ContractStatisticsService.summarize, dựng workbook Excel và ghi AuditLog với chuỗi bộ lọc đầy đủ.
     */
    @PreAuthorize(VIEW_AUTHORIZATION)
    public ReportExportFile exportContracts(
            LocalDate fromDate, LocalDate toDate, LocalDate reportDate, int expiringWithinDays, Long departmentId) {
        AuthenticatedAccount actor = currentActor();
        // Match the JSON endpoint's defaults and record the effective, evaluated date.
        LocalDate evaluatedAt = reportDate == null ? LocalDate.now() : reportDate;
        ContractStatisticsResponse report = contractStatistics.summarize(
                fromDate, toDate, evaluatedAt, expiringWithinDays, departmentId);
        String filters = periodFilters(report.fromDate(), report.toDate())
                + "; reportDate=" + report.reportDate()
                + "; expiringWithinDays=" + report.expiringWithinDays()
                + "; departmentId=" + (report.departmentId() == null ? "ALL" : report.departmentId());
        return completeExport(actor, "contracts-report.xlsx", excelWriter.contracts(report, "HR".equals(actor.roleCode())),
                "CONTRACTS", "contracts", filters);
    }

    /**
     * Chức năng: Xuất báo cáo thống kê ngày công, nghỉ phép và tăng ca toàn công ty ra tệp Excel.
     * Đầu vào / Annotation: @PreAuthorize(VIEW_AUTHORIZATION); fromDate, toDate.
     * Xử lý & Kết quả: Gọi WorkStatisticsService.summarize, xuất file work-report.xlsx và ghi AuditLog.
     */
    @PreAuthorize(VIEW_AUTHORIZATION)
    public ReportExportFile exportWork(LocalDate fromDate, LocalDate toDate) {
        AuthenticatedAccount actor = currentActor();
        WorkStatisticsResponse report = workStatistics.summarize(fromDate, toDate);
        return completeExport(actor, "work-report.xlsx", excelWriter.work(report, "HR".equals(actor.roleCode())),
                "WORK", "attendance_records", periodFilters(report.fromDate(), report.toDate()));
    }

    /**
     * Chức năng: Xuất báo cáo chấm công, nghỉ phép và tăng ca riêng cho một phòng ban ra tệp Excel.
     * Đầu vào / Annotation: @PreAuthorize(VIEW_AUTHORIZATION); fromDate, toDate, departmentId.
     * Xử lý & Kết quả: Gọi ReportDepartmentService.work, tạo file Excel theo phòng ban và ghi AuditLog.
     */
    @PreAuthorize(VIEW_AUTHORIZATION)
    public ReportExportFile exportWorkForDepartment(LocalDate fromDate, LocalDate toDate,long departmentId) {
        var actor=currentActor(); var report=departmentReports.work(fromDate,toDate,departmentId);
        return completeExport(actor,"work-report.xlsx",excelWriter.work(report,false,departmentId),"WORK","attendance_records",periodFilters(fromDate,toDate)+"; departmentId="+departmentId);
    }

    /**
     * Chức năng: Xuất báo cáo tổng hợp quỹ lương toàn công ty (chọn đợt chốt mới nhất mỗi kỳ) ra tệp Excel.
     * Đầu vào / Annotation: @PreAuthorize kiểm tra quyền xem báo cáo lương (PayrollStatisticsService.VIEW_AUTHORIZATION); fromDate, toDate.
     * Xử lý & Kết quả: Gọi PayrollStatisticsService.summarize, dựng file payroll-report.xlsx và ghi AuditLog.
     */
    @PreAuthorize(PayrollStatisticsService.VIEW_AUTHORIZATION)
    public ReportExportFile exportPayroll(LocalDate fromDate, LocalDate toDate) {
        AuthenticatedAccount actor = currentActor();
        PayrollStatisticsResponse report = payrollStatistics.summarize(fromDate, toDate);
        return completeExport(actor, "payroll-report.xlsx", excelWriter.payroll(report, "HR".equals(actor.roleCode())),
                "PAYROLL", "payroll_batches", periodFilters(report.fromDate(), report.toDate())
                        + "; batchSelection=LATEST_FINALIZED_PER_PERIOD");
    }

    /**
     * Chức năng: Xuất báo cáo tổng hợp quỹ lương của một phòng ban ra tệp Excel.
     * Đầu vào / Annotation: @PreAuthorize kiểm tra quyền xem báo cáo lương; fromDate, toDate, departmentId.
     * Xử lý & Kết quả: Gọi ReportDepartmentService.payroll, dựng file Excel và ghi nhận AuditLog.
     */
    @PreAuthorize(PayrollStatisticsService.VIEW_AUTHORIZATION)
    public ReportExportFile exportPayrollForDepartment(LocalDate fromDate, LocalDate toDate,long departmentId) {
        var actor=currentActor(); var report=departmentReports.payroll(fromDate,toDate,departmentId);
        return completeExport(actor,"payroll-report.xlsx",excelWriter.payroll(report,false,departmentId),"PAYROLL","payroll_batches",periodFilters(fromDate,toDate)+"; departmentId="+departmentId+"; batchSelection=LATEST_FINALIZED_PER_PERIOD");
    }

    /**
     * Chức năng: Hoàn tất thao tác xuất báo cáo bằng cách ghi nhận AuditLog ngay và đóng gói file kết quả.
     * Đầu vào: actor (người thực hiện), fileName, content (mảng byte Excel), reportCode, targetTable, filters.
     * Xử lý & Kết quả: Gọi auditLogs.saveAndFlush để ghi vết kiểm toán và trả về ReportExportFile.
     */
    private ReportExportFile completeExport(
            AuthenticatedAccount actor, String fileName, byte[] content,
            String reportCode, String targetTable, String filters) {
        // Flush now; the service transaction commits before file bytes reach the controller.
        auditLogs.saveAndFlush(AuditLog.forReportExport(actor.accountId(), reportCode, targetTable, filters));
        return new ReportExportFile(fileName, content);
    }

    /**
     * Chức năng: Lấy thông tin tài khoản đang đăng nhập từ SecurityContext để xác thực người xuất báo cáo.
     * Đầu vào: Không có (đọc từ SecurityContextHolder).
     * Xử lý & Kết quả: Kiểm tra principal là AuthenticatedAccount hợp lệ; ném AccessDeniedException nếu chưa xác thực.
     */
    private AuthenticatedAccount currentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        // Chặn xuất báo cáo nếu phiên đăng nhập không hợp lệ hoặc thiếu accountId để ghi AuditLog
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AuthenticatedAccount actor)
                || actor.accountId() == null) {
            throw new AccessDeniedException("Không xác định được tài khoản xuất báo cáo.");
        }
        return actor;
    }

    /**
     * Chức năng: Định dạng cặp ngày lọc thành chuỗi chuẩn để lưu vào chi tiết AuditLog.
     * Đầu vào: fromDate, toDate.
     * Xử lý & Kết quả: Trả về chuỗi "fromDate=...; toDate=...".
     */
    private String periodFilters(LocalDate fromDate, LocalDate toDate) {
        return "fromDate=" + fromDate + "; toDate=" + toDate;
    }
}
