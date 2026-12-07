package com.hrm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import com.hrm.dto.*;
import com.hrm.enums.AllowanceCalculationBasis;
import com.hrm.enums.AllowanceAmountType;
import com.hrm.exception.BusinessException;
import com.hrm.model.EmployeeAllowance;
import com.hrm.repository.EmployeeAllowanceRepository;
import com.hrm.repository.EmployeeRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service tính toán chi tiết các khoản phụ cấp cho nhân viên trong một kỳ lương.
 * Đánh dấu @Service, hỗ trợ 3 cơ sở tính phụ cấp (THEO_KY phân bổ theo ngày lịch, THEO_NGAY_CONG, THEO_GIO_CONG) và chuẩn hóa làm tròn tổng VND.
 */
@Service
public class AllowanceCalculationService {
    private final EmployeeRepository employees;
    private final EmployeeAllowanceRepository allowances;
    private final AllowancePeriodReader periods;
    private final AllowanceWorkSource workSource;
    private final SalaryRateService salaryRates;
    private final String periodPolicy;
    private final String policyVersion;
    private PayrollExecutionService payrollExecutionService;

    /**
     * Chức năng: Khởi tạo AllowanceCalculationService với các repository, nguồn công, bảng lương cơ bản và cấu hình chính sách kỳ.
     * Đầu vào: employees, allowances, periods, workSource, salaryRates và các giá trị cấu hình @Value (periodPolicy, policyVersion).
     * Xử lý & Kết quả: Lưu các dependency và tham số chính sách phân bổ phụ cấp theo kỳ.
     */
    public AllowanceCalculationService(EmployeeRepository employees, EmployeeAllowanceRepository allowances,
            AllowancePeriodReader periods, AllowanceWorkSource workSource, SalaryRateService salaryRates,
            @Value("${hrm.allowance.period-policy:CALENDAR_DAY_PRORATION}") String periodPolicy,
            @Value("${hrm.allowance.policy-version:HRM-2026.1}") String policyVersion) {
        this.employees = employees;
        this.allowances = allowances;
        this.periods = periods;
        this.workSource = workSource;
        this.salaryRates = salaryRates;
        this.periodPolicy = periodPolicy;
        this.policyVersion = policyVersion;
    }

    /**
     * Chức năng: Tiêm tùy chọn PayrollExecutionService theo cơ chế lazy để đồng bộ phụ cấp thâm niên trước khi tính.
     * Đầu vào: @Autowired(required = false) và @Lazy trên PayrollExecutionService.
     * Xử lý & Kết quả: Gán payrollExecutionService nhằm tránh vòng phụ thuộc khi khởi tạo bean.
     */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    public void setPayrollExecutionService(PayrollExecutionService payrollExecutionService) {
        this.payrollExecutionService = payrollExecutionService;
    }

    /**
     * Chức năng: Tính toán phụ cấp chính thức cho nhân viên trong kỳ lương (yêu cầu chính sách kỳ đã xác nhận).
     * Đầu vào: @Transactional; employeeId (ID nhân viên), periodId (ID kỳ lương).
     * Xử lý & Kết quả: Ủy quyền cho hàm calculate(..., draft = false) và trả về AllowanceCalculationResult.
     */
    @Transactional
    public AllowanceCalculationResult calculate(Long employeeId, Long periodId) {
        return calculate(employeeId, periodId, false);
    }

    /**
     * Chức năng: Tính toán phụ cấp ở chế độ nháp/xem trước (cho phép chạy khi chính sách kỳ chưa chốt).
     * Đầu vào: employeeId (ID nhân viên), periodId (ID kỳ lương).
     * Xử lý & Kết quả: Ủy quyền cho hàm calculate(..., draft = true) và trả về AllowanceCalculationResult.
     */
    AllowanceCalculationResult calculateForDraft(Long employeeId, Long periodId) {
        return calculate(employeeId, periodId, true);
    }

    /**
     * Chức năng: Thực hiện toàn bộ quy trình tính từng dòng phụ cấp và tổng hợp số tiền cuối kỳ cho nhân viên.
     * Đầu vào: employeeId (ID nhân viên), periodId (ID kỳ lương), draft (true nếu tính nháp, false nếu tính chính thức).
     * Xử lý & Kết quả: Khóa nhân viên qua employees.findByIdForUpdate, đọc kỳ qua periods.get, đồng bộ thâm niên, kiểm tra giao thoa phụ cấp, tải dữ liệu công nếu cần, tính từng AllowanceLine và cộng tử số chung để làm tròn HALF_UP chính xác ở tổng cuối.
     */
    private AllowanceCalculationResult calculate(Long employeeId, Long periodId, boolean draft) {
        var employee = employees.findByIdForUpdate(employeeId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không có nhân viên"));
        var period = periods.get(periodId);
        if (payrollExecutionService != null) {
            payrollExecutionService.ensureSeniorityAllowancesSynced(period.to());
        }
        // Giới hạn kỳ tính hợp lệ trong phạm vi tối đa 1 năm (1 đến 366 ngày)
        if (period.to().isBefore(period.from()) || ChronoUnit.DAYS.between(period.from(), period.to()) > 365) {
            throw bad("Kỳ tính phải từ 1 đến 366 ngày");
        }
        var rows = allowances.findIntersecting(employeeId, period.from(), period.to());
        verifyAssignments(rows, period);
        // Chỉ tải dữ liệu chấm công nếu có ít nhất một khoản phụ cấp tính theo ngày công hoặc giờ công
        boolean needsWork = rows.stream().anyMatch(a -> a.getCalculationBasis() != AllowanceCalculationBasis.THEO_KY);
        AllowanceWorkData work = needsWork ? workSource.load(employeeId, period.from(), period.to()) : null;
        Map<LocalDate, EligibleAllowanceDay> days = needsWork ? validateWork(work, employeeId, period) : Map.of();
        List<AllowanceLine> result = new ArrayList<>();
        Map<LocalDate, SalaryRateSegment> salaryReferences = new HashMap<>();
        int periodDays = inclusiveDays(period.from(), period.to());
        BigDecimal divisor = BigDecimal.valueOf(periodDays);
        // A shared denominator keeps the final HALF_UP exact, even when individual fractions repeat.
        BigDecimal totalNumerator = BigDecimal.ZERO;
        for (var a : rows) {
            LocalDate from = max(a.getEffectiveFrom(), period.from());
            LocalDate to = a.getEffectiveTo() == null ? period.to() : min(a.getEffectiveTo(), period.to());
            boolean calendarProration = a.getCalculationBasis() == AllowanceCalculationBasis.THEO_KY;
            if (calendarProration) {
                // Cắt khoảng hiệu lực phụ cấp THEO_KY theo ngày vào làm và ngày nghỉ việc của nhân viên
                if (employee.getHireDate() != null) from = max(from, employee.getHireDate());
                if (employee.getTerminationDate() != null) to = min(to, employee.getTerminationDate());
                if (to.isBefore(from)) continue;
                // Tính lương chính thức yêu cầu chính sách phân bổ theo ngày lịch phải được xác nhận
                if (!draft && (!"CALENDAR_DAY_PRORATION".equals(periodPolicy) || policyVersion == null
                        || policyVersion.isBlank() || "UNCONFIRMED".equalsIgnoreCase(policyVersion.trim()))) {
                    throw bad("THEO_KY chưa có chính sách được xác nhận");
                }
            }
            int effectiveDays = inclusiveDays(from, to);
            SalaryRateSegment salaryReference = null;
            BigDecimal unitAmount = a.getAmount();
            // Nếu phụ cấp tính theo % lương cơ bản, quy đổi đơn giá dựa trên mức lương tại ngày hiệu lực phụ cấp
            if (a.getAmountType() == AllowanceAmountType.PERCENT_BASE_SALARY) {
                salaryReference = salaryReferences.computeIfAbsent(a.getEffectiveFrom(),
                        date -> salaryRates.getRateAt(employeeId, date));
                unitAmount = salaryReference.baseSalary().multiply(a.getAmount()).movePointLeft(2);
            }
            BigDecimal units = BigDecimal.ZERO;
            BigDecimal raw;
            BigDecimal numerator;
            String source, version;
            if (calendarProration) {
                // Phân bổ theo tỷ lệ số ngày hiệu lực trên tổng số ngày của kỳ lương
                var coveredDays = BigDecimal.valueOf(effectiveDays);
                units = decimalRatio(coveredDays, divisor);
                numerator = unitAmount.multiply(coveredDays);
                raw = decimalRatio(numerator, divisor);
                source = "payroll_periods/" + period.periodId();
                version = draft ? "DRAFT-CALENDAR-DAY-PRORATION" : policyVersion;
            } else {
                // Cộng dồn số ngày công hoặc giờ công hợp lệ từng ngày trong khoảng hiệu lực
                for (int i = 0; i < effectiveDays; i++) {
                    var day = days.get(from.plusDays(i));
                    units = units.add(
                            a.getCalculationBasis() == AllowanceCalculationBasis.THEO_NGAY_CONG ? day.eligibleDays()
                                    : day.eligibleHours());
                }
                source = work.sourceReference();
                version = work.policyVersion();
                raw = unitAmount.multiply(units);
                numerator = raw.multiply(divisor);
            }
            result.add(new AllowanceLine(a.getEmployeeAllowanceId(), a.getAllowanceType().getAllowanceTypeId(),
                    a.getAllowanceType().getTypeCode(), from, to, a.getCalculationBasis(), unitAmount, units, raw,
                    source, version, a.getAllowanceType().isTaxable(), a.getAllowanceType().isCountsForSocialInsurance(),
                    effectiveDays, periodDays, a.getAmountType(), a.getAmount(), salaryReference));
            totalNumerator = totalNumerator.add(numerator);
        }
        return new AllowanceCalculationResult(employeeId, period, List.copyOf(result),
                decimalRatio(totalNumerator, divisor), "TOTAL_HALF_UP_VND",
                totalNumerator.divide(divisor, 0, RoundingMode.HALF_UP));
    }

    /**
     * Chức năng: Tính số ngày bao gồm cả hai đầu mốc [from, to].
     * Đầu vào: from (ngày bắt đầu), to (ngày kết thúc).
     * Xử lý & Kết quả: Dùng ChronoUnit.DAYS.between(from, to) + 1 và trả về kiểu int.
     */
    private int inclusiveDays(LocalDate from, LocalDate to) {
        return Math.toIntExact(ChronoUnit.DAYS.between(from, to)) + 1;
    }

    /**
     * Chức năng: Chia hai số thập phân với độ chính xác tối thiểu 16 chữ số sau dấu phẩy để hạn chế sai số làm tròn trung gian.
     * Đầu vào: numerator (tử số), denominator (mẫu số).
     * Xử lý & Kết quả: Chia theo RoundingMode.HALF_UP và trả về BigDecimal.
     */
    private BigDecimal decimalRatio(BigDecimal numerator, BigDecimal denominator) {
        return numerator.divide(denominator, Math.max(16, numerator.scale()), RoundingMode.HALF_UP);
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ của các khoản phụ cấp và phát hiện các khoản cùng loại bị chồng chéo thời gian trong kỳ.
     * Đầu vào: rows (danh sách EmployeeAllowance giao với kỳ), p (AllowancePeriod).
     * Xử lý & Kết quả: Kiểm tra giá trị âm, phần trăm > 100%, thiếu cơ sở tính hoặc hai khoản cùng allowanceTypeId trùng khoảng ngày hiệu lực; ném lỗi 409 nếu vi phạm.
     */
    private void verifyAssignments(List<EmployeeAllowance> rows, AllowancePeriod p) {
        for (int i = 0; i < rows.size(); i++) {
            var a = rows.get(i);
            // Chặn dữ liệu phụ cấp âm, thiếu loại/cơ sở tính hoặc vượt quá 100% lương cơ bản
            if (a.getAmount() == null || a.getAmount().signum() < 0 || a.getCalculationBasis() == null
                    || a.getAmountType() == null || (a.getAmountType() == AllowanceAmountType.PERCENT_BASE_SALARY
                    && a.getAmount().compareTo(BigDecimal.valueOf(100)) > 0))
                throw bad("Dữ liệu phụ cấp không hợp lệ");
            for (int j = 0; j < i; j++) {
                var b = rows.get(j);
                // Chặn hai bản ghi phụ cấp cùng loại bị giao nhau về mặt thời gian trong kỳ đang tính
                if (a.getAllowanceType().getAllowanceTypeId().equals(b.getAllowanceType().getAllowanceTypeId()) &&
                        !max(max(a.getEffectiveFrom(), b.getEffectiveFrom()), p.from()).isAfter(
                                min(min(a.getEffectiveTo() == null ? p.to() : a.getEffectiveTo(),
                                        b.getEffectiveTo() == null ? p.to() : b.getEffectiveTo()), p.to()))) {
                    throw bad("Nguồn có khoản cùng loại bị chồng thời gian");
                }
            }
        }
    }

    /**
     * Chức năng: Kiểm tra tính đầy đủ và hợp lệ của dữ liệu công trả về từ AllowanceWorkSource.
     * Đầu vào: w (AllowanceWorkData), employeeId (ID nhân viên), p (kỳ lương).
     * Xử lý & Kết quả: Đảm bảo khớp nhân viên/khoảng ngày kỳ lương, không trùng hoặc thiếu ngày nào trong kỳ, ngày công thuộc [0, 1] và giờ công thuộc [0, 24]; trả về Map theo từng LocalDate.
     */
    private Map<LocalDate, EligibleAllowanceDay> validateWork(AllowanceWorkData w, Long employeeId, AllowancePeriod p) {
        // Kiểm tra thông tin tổng quát của nguồn công phải khớp nhân viên, kỳ lương và có nguồn/phiên bản rõ ràng
        if (w == null || !employeeId.equals(w.employeeId()) || !p.from().equals(w.from()) || !p.to().equals(w.to()) ||
                w.days() == null || w.sourceReference() == null || w.sourceReference().isBlank() ||
                w.policyVersion() == null || w.policyVersion().isBlank())
            throw bad("Nguồn công sai phạm vi hoặc thiếu căn cứ");
        Map<LocalDate, EligibleAllowanceDay> map = new HashMap<>();
        for (var d : w.days()) {
            // Đảm bảo mỗi ngày nằm trong kỳ, không trùng lặp và số công/giờ nằm trong ngưỡng vật lý hợp lệ
            if (d == null || d.date() == null || d.date().isBefore(p.from()) || d.date().isAfter(p.to()) ||
                    d.eligibleDays() == null || d.eligibleHours() == null || d.eligibleDays().signum() < 0 ||
                    d.eligibleHours().signum() < 0 || d.eligibleDays().compareTo(BigDecimal.ONE) > 0 ||
                    d.eligibleHours().compareTo(new BigDecimal("24")) > 0 || map.putIfAbsent(d.date(), d) != null) {
                throw bad("Nguồn công có ngày trùng/ngoài kỳ hoặc số công/giờ không hợp lệ");
            }
        }
        // Bắt buộc nguồn công phải trả về đủ tất cả các ngày trong kỳ (ngày không hưởng phải ghi rõ 0)
        if (map.size() != ChronoUnit.DAYS.between(p.from(), p.to()) + 1)
            throw bad("Nguồn công thiếu ngày; ngày không hưởng phải trả rõ 0");
        return map;
    }

    /**
     * Chức năng: Trả về ngày nhỏ hơn (sớm hơn) trong hai mốc ngày.
     * Đầu vào: a, b (hai đối tượng LocalDate).
     * Xử lý & Kết quả: So sánh isBefore và trả về mốc ngày sớm hơn.
     */
    private LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    /**
     * Chức năng: Trả về ngày lớn hơn (muộn hơn) trong hai mốc ngày.
     * Đầu vào: a, b (hai đối tượng LocalDate).
     * Xử lý & Kết quả: So sánh isAfter và trả về mốc ngày muộn hơn.
     */
    private LocalDate max(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    /**
     * Chức năng: Tạo nhanh ngoại lệ BusinessException với mã lỗi 409 CONFLICT.
     * Đầu vào: m (nội dung thông báo lỗi).
     * Xử lý & Kết quả: Trả về BusinessException(HttpStatus.CONFLICT, m).
     */
    private BusinessException bad(String m) {
        return new BusinessException(HttpStatus.CONFLICT, m);
    }
}
