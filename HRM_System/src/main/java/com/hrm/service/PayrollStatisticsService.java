package com.hrm.service;

import com.hrm.dto.PayrollStatisticsResponse;
import com.hrm.dto.PayrollStatisticsResponse.Amounts;
import com.hrm.dto.PayrollStatisticsResponse.BatchSummary;
import com.hrm.repository.PayrollStatisticsRepository;
import com.hrm.repository.projection.PayrollStatisticsRow;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Service thống kê quỹ lương tổng hợp theo khoảng thời gian từ các đợt bảng lương đã chốt.
 * Hỗ trợ phân tách phạm vi dữ liệu giữa ADMIN (toàn hệ thống) và HR (theo phòng ban được giao).
 * {@code @Service}: đánh dấu bean tầng nghiệp vụ trong Spring container.
 */
@Service
public class PayrollStatisticsService {

    /** Biểu thức SpEL kiểm tra quyền ADMIN kèm quyền xem báo cáo và xem bảng lương. */
    public static final String VIEW_AUTHORIZATION = "hasRole('ADMIN')"
            + " and hasAuthority('REPORT_VIEW') and hasAuthority('PAYROLL_VIEW')";

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(4);
    private static final LocalDate LAST_REPORT_DATE = LocalDate.of(9999, 12, 31);

    private final PayrollStatisticsRepository repository;
    @org.springframework.beans.factory.annotation.Autowired private HrScopedReportService hrReports;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    private PayrollExecutionService payrollExecutionService;

    /** Khởi tạo service với repository truy vấn dữ liệu thống kê bảng lương. */
    public PayrollStatisticsService(PayrollStatisticsRepository repository) {
        this.repository = repository;
    }

    /**
     * Chức năng: Tổng hợp số liệu quỹ lương (thu nhập Gross, phụ cấp, thưởng, khấu trừ, thực lĩnh) trong khoảng ngày chỉ định.
     * Đầu vào / Annotation: {@code fromDate}, {@code toDate} là khoảng ngày lọc kỳ lương;
     * {@code @PreAuthorize} giới hạn quyền truy cập theo {@link #VIEW_AUTHORIZATION}; {@code @Transactional} đảm bảo nhất quán nếu cần nâng cấp batch cũ.
     * Xử lý & Kết quả: Kiểm tra hợp lệ khoảng ngày, nâng cấp batch cũ (nếu có), phân nhánh theo scope HR hoặc truy vấn toàn bộ batch đã chốt và trả về {@link PayrollStatisticsResponse}.
     */
    @PreAuthorize(VIEW_AUTHORIZATION)
    @Transactional
    public PayrollStatisticsResponse summarize(LocalDate fromDate, LocalDate toDate) {
        // Kiểm tra bắt buộc nhập đủ ngày bắt đầu, ngày kết thúc và đảm bảo thứ tự thời gian hợp lệ
        if (fromDate == null || toDate == null) {
            throw new IllegalArgumentException("fromDate và toDate là bắt buộc");
        }
        if (fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException("fromDate không được sau toDate");
        }
        // Match the stored first/last dates used by payroll closing; do not shift the last day.
        if (fromDate.getYear() < 1 || toDate.isAfter(LAST_REPORT_DATE)) {
            throw new IllegalArgumentException("Kỳ báo cáo phải nằm từ 0001-01-01 đến 9999-12-31");
        }

        // Chuẩn hóa/nâng cấp dữ liệu các đợt lương cũ nếu dịch vụ xử lý lương khả dụng
        if (payrollExecutionService != null) {
            payrollExecutionService.upgradeAllLegacyBatchesIfNeeded();
        }

        // Nếu người gọi là HR thì chỉ thống kê theo phạm vi phòng ban được phân công
        if (PersonnelScopeService.isHr()) return hrReports.payroll(fromDate, toDate);

        List<PayrollStatisticsRow> rows = repository.summarizeFinalizedBatches(fromDate, toDate);
        List<BatchSummary> batches = new ArrayList<>();
        long payrollRecordCount = 0;
        Amounts totals = amounts(ZERO, ZERO, ZERO, ZERO);

        // Duyệt từng đợt bảng lương đã chốt để lập danh sách chi tiết và cộng dồn tổng quỹ lương toàn kỳ
        for (PayrollStatisticsRow row : rows) {
            Amounts batchTotals = amounts(
                    row.getGrossPayroll(), row.getAllowances(), row.getBonuses(), row.getDeductions());
            long employeeCount = row.getEmployeeCount();
            batches.add(new BatchSummary(
                    row.getPeriodId(), row.getPeriodCode(), row.getPeriodStart(), row.getPeriodEnd(),
                    row.getBatchId(), row.getVersionNo(), employeeCount, batchTotals));
            payrollRecordCount += employeeCount;
            totals = amounts(
                    totals.grossPayroll().add(batchTotals.grossPayroll()),
                    totals.allowances().add(batchTotals.allowances()),
                    totals.bonuses().add(batchTotals.bonuses()),
                    totals.deductions().add(batchTotals.deductions()));
        }

        return new PayrollStatisticsResponse(
                fromDate, toDate, batches.size(), payrollRecordCount, totals, List.copyOf(batches));
    }

    /**
     * Chức năng: Đóng gói bộ giá trị tiền lương và tự động tính tổng thực lĩnh (Gross - Deductions).
     * Đầu vào: Tổng thu nhập {@code gross}, phụ cấp {@code allowances}, thưởng {@code bonuses} và khấu trừ {@code deductions}.
     * Kết quả: Đối tượng {@link Amounts} bất biến phục vụ tổng hợp thống kê.
     */
    private Amounts amounts(BigDecimal gross, BigDecimal allowances, BigDecimal bonuses, BigDecimal deductions) {
        return new Amounts(gross, allowances, bonuses, deductions, gross.subtract(deductions));
    }
}
