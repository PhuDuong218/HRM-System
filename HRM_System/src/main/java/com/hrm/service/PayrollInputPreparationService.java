package com.hrm.service;

import com.hrm.dto.AllowanceCalculationResult;
import com.hrm.dto.AllowancePeriod;
import com.hrm.dto.DecisionPayrollResult;
import com.hrm.dto.SalaryRateSegment;
import com.hrm.enums.EmploymentStatus;
import com.hrm.exception.BusinessException;
import com.hrm.repository.EmployeeRepository;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Prepares source data for payroll without applying payroll formulas or persisting a batch. */
/**
 * Service chuẩn bị và gom dữ liệu đầu vào phục vụ tính lương (`@Service`).
 * Tổng hợp thông tin nhân sự, mức lương theo giai đoạn, phụ cấp và quyết định thưởng/phạt cho từng nhân viên
 * mà chưa áp dụng công thức tính lương hay lưu đợt bảng lương vào cơ sở dữ liệu.
 */
@Service
public class PayrollInputPreparationService {
    /**
     * Các giai đoạn đọc dữ liệu nguồn của một nhân viên để truy vết lỗi cụ thể:
     * `EMPLOYMENT` (hồ sơ làm việc), `SALARY` (hợp đồng & bậc lương),
     * `ALLOWANCE` (phụ cấp), `DECISION` (quyết định thưởng/phạt).
     */
    public enum Stage { EMPLOYMENT, SALARY, ALLOWANCE, DECISION }

    /**
     * Dữ liệu đầu vào hợp lệ đã chuẩn hóa cho một nhân viên trong kỳ lương
     * (khoảng ngày làm việc thực tế, các đoạn mức lương, kết quả phụ cấp và quyết định).
     */
    public record EmployeeInput(Long employeeId, String employeeCode, String fullName,
            LocalDate employedFrom, LocalDate employedTo, List<SalaryRateSegment> salarySegments,
            AllowanceCalculationResult allowances, DecisionPayrollResult decisions) {}

    /**
     * Thông tin lỗi nghiệp vụ phát sinh ở một giai đoạn (`Stage`) khi đọc dữ liệu của một nhân viên.
     */
    public record EmployeeIssue(Long employeeId, String employeeCode, Stage stage, int status, String message) {}

    /**
     * Kết quả chuẩn bị dữ liệu toàn kỳ lương gồm: thông tin kỳ (`period`),
     * danh sách nhân viên đủ dữ liệu (`employees`) và danh sách lỗi theo từng nhân viên (`issues`).
     */
    public record Preparation(AllowancePeriod period, List<EmployeeInput> employees, List<EmployeeIssue> issues) {}

    private final EmployeeRepository employees;
    private final AllowancePeriodReader periods;
    private final SalaryRateService salaryRates;
    private final AllowanceCalculationService allowances;
    private final DecisionPayrollService decisions;
    private final TransactionTemplate employeeRead;

    /**
     * Khởi tạo service với các nguồn đọc dữ liệu lương và cấu hình `TransactionTemplate` (`employeeRead`).
     * Dùng `@Qualifier("transactionManager")` và thiết lập `PROPAGATION_REQUIRES_NEW` + `readOnly = true`
     * để mỗi nhân viên được đọc trong một giao dịch độc lập, tránh rollback dây chuyền.
     */
    public PayrollInputPreparationService(EmployeeRepository employees, AllowancePeriodReader periods,
            SalaryRateService salaryRates, AllowanceCalculationService allowances, DecisionPayrollService decisions,
            @Qualifier("transactionManager") PlatformTransactionManager transactionManager) {
        this.employees = employees;
        this.periods = periods;
        this.salaryRates = salaryRates;
        this.allowances = allowances;
        this.decisions = decisions;
        this.employeeRead = new TransactionTemplate(transactionManager);
        this.employeeRead.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.employeeRead.setReadOnly(true);
    }

    /**
     * Chức năng: Chuẩn bị dữ liệu đầu vào tính lương chính thức trong khoảng `[from, to]`.
     * Xử lý & Kết quả: Gọi `prepare(from, to, false)` và trả về `Preparation`.
     */
    public Preparation prepare(LocalDate from, LocalDate to) {
        return prepare(from, to, false);
    }

    /**
     * Chức năng: Chuẩn bị dữ liệu đầu vào ở chế độ xem trước/nháp (`draft = true`) trong khoảng `[from, to]`.
     * Xử lý & Kết quả: Gọi `prepare(from, to, true)` để tính phụ cấp nháp và trả về `Preparation`.
     */
    Preparation prepareDraft(LocalDate from, LocalDate to) {
        return prepare(from, to, true);
    }

    /**
     * Chức năng: Điều phối đọc dữ liệu nguồn cho toàn bộ nhân viên có thời gian làm việc giao với kỳ `[from, to]`.
     * Đầu vào: `from`, `to` (khoảng ngày kỳ lương), `draft` (chế độ nháp hay chính thức).
     * Xử lý & Kết quả: Kiểm tra khoảng ngày hợp lệ (1–366 ngày), đọc kỳ qua `AllowancePeriodReader`,
     * đọc từng nhân viên trong giao dịch riêng qua `employeeRead` để tách biệt lỗi vào `issues`, trả về `Preparation`.
     */
    private Preparation prepare(LocalDate from, LocalDate to, boolean draft) {
        // Kiểm tra tính hợp lệ của khoảng ngày và giới hạn độ dài kỳ lương tối đa 366 ngày
        if (from == null || to == null || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 365)
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Kỳ lương phải từ 1 đến 366 ngày");
        var period = periods.getByDates(from, to);
        var ready = new ArrayList<EmployeeInput>();
        var issues = new ArrayList<EmployeeIssue>();
        for (var employee : employees.findEmployedDuring(from, to)) {
            Long employeeId = employee.getEmployeeId();
            try {
                // A business failure can mark the source transaction rollback-only. Keep it local to this employee.
                // Thực thi đọc dữ liệu trong transaction REQUIRES_NEW riêng cho từng nhân viên
                ready.add(employeeRead.execute(status -> readEmployee(employeeId, period, draft)));
            } catch (SourceFailure failure) {
                // Ghi nhận lỗi của riêng nhân viên vào danh sách issues để tiếp tục xử lý những người còn lại
                issues.add(new EmployeeIssue(employeeId, employee.getEmployeeCode(), failure.stage,
                        failure.cause.getStatus().value(), failure.cause.getMessage()));
            }
        }
        return new Preparation(period, List.copyOf(ready), List.copyOf(issues));
    }

    /**
     * Chức năng: Đọc đầy đủ dữ liệu nguồn (nhân sự, mức lương, phụ cấp, quyết định) cho một nhân viên trong kỳ.
     * Xử lý & Kết quả: Khóa bản ghi nhân viên (`findByIdForUpdate`), xác định khoảng làm việc giao với kỳ,
     * gọi `SalaryRateService`, `AllowanceCalculationService`, `DecisionPayrollService` qua `read(...)` và trả về `EmployeeInput`.
     */
    private EmployeeInput readEmployee(Long employeeId, AllowancePeriod period, boolean draft) {
        var employee = read(Stage.EMPLOYMENT, () -> employees.findByIdForUpdate(employeeId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không có nhân viên")));
        var hire = employee.getHireDate();
        var end = employee.getTerminationDate();
        // Bắt buộc phải có ngày vào làm và (nếu trạng thái đã nghỉ) phải có ngày nghỉ việc
        if (hire == null || (end == null && employee.getEmploymentStatus() == EmploymentStatus.DA_NGHI)) {
            throw new SourceFailure(Stage.EMPLOYMENT,
                    new BusinessException(HttpStatus.CONFLICT, "Thiếu ngày bắt đầu hoặc ngày nghỉ việc"));
        }
        LocalDate from = hire.isAfter(period.from()) ? hire : period.from();
        LocalDate to = end != null && end.isBefore(period.to()) ? end : period.to();
        // Chặn nếu khoảng thời gian công tác thực tế không còn giao với kỳ lương
        if (to.isBefore(from)) {
            throw new SourceFailure(Stage.EMPLOYMENT,
                    new BusinessException(HttpStatus.CONFLICT, "Quan hệ làm việc không còn giao với kỳ"));
        }
        var segments = read(Stage.SALARY, () -> salaryRates.getRatesForPeriod(employeeId, from, to));
        var allowanceResult = read(Stage.ALLOWANCE, () -> draft ? allowances.calculateForDraft(employeeId, period.periodId()) : allowances.calculate(employeeId, period.periodId()));
        var decisionResult = read(Stage.DECISION, () -> decisions.getForPeriod(employeeId, period.periodId()));
        return new EmployeeInput(employeeId, employee.getEmployeeCode(), employee.getFullName(), from, to,
                segments, allowanceResult, decisionResult);
    }

    /**
     * Chức năng: Hàm bọc thao tác đọc dữ liệu tại một bước (`Stage`), chuyển `BusinessException` thành `SourceFailure`.
     */
    private <T> T read(Stage stage, Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (BusinessException cause) {
            throw new SourceFailure(stage, cause);
        }
    }

    /**
     * Ngoại lệ nội bộ dùng để gắn thông tin giai đoạn lỗi (`Stage`) và nguyên nhân (`BusinessException`).
     */
    private static class SourceFailure extends RuntimeException {
        private final Stage stage;
        private final BusinessException cause;

        private SourceFailure(Stage stage, BusinessException cause) {
            super(cause);
            this.stage = stage;
            this.cause = cause;
        }
    }
}
