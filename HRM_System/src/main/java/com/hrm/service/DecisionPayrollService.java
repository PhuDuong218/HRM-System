package com.hrm.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.temporal.ChronoUnit;
import java.util.*;
import com.hrm.dto.*;
import com.hrm.enums.*;
import com.hrm.exception.BusinessException;
import com.hrm.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service tổng hợp các khoản cộng thêm và khấu trừ lương phát sinh từ quyết định nhân sự đã được phê duyệt trong một kỳ lương.
 * {@code @Service} đánh dấu tầng xử lý nghiệp vụ kết nối giữa phân hệ Quyết định nhân sự và Bảng lương.
 */
@Service
public class DecisionPayrollService {
    private final EmployeeRepository employees;
    private final EmployeeDecisionRepository decisions;
    private final AllowancePeriodReader periods;
    private final DecisionPayrollPolicy policy;
    private final JdbcTemplate jdbc;

    /**
     * Khởi tạo service tổng hợp quyết định tính lương với các repository, bộ đọc kỳ lương, chính sách lương và {@code JdbcTemplate}.
     *
     * @param employees repository truy vấn và khóa bản ghi nhân viên
     * @param decisions repository truy vấn quyết định nhân sự
     * @param periods thành phần đọc thông tin khoảng ngày kỳ lương
     * @param policy chính sách kiểm tra xác nhận cộng/trừ quyết định
     * @param jdbc đối tượng truy vấn kiểm tra kỳ lương chồng lấn
     */
    public DecisionPayrollService(EmployeeRepository employees, EmployeeDecisionRepository decisions,
            AllowancePeriodReader periods, DecisionPayrollPolicy policy, JdbcTemplate jdbc) {
        this.employees = employees;
        this.decisions = decisions;
        this.periods = periods;
        this.policy = policy;
        this.jdbc = jdbc;
    }

    /**
     * Chức năng: Tính toán chi tiết và tổng số tiền cộng/trừ từ các quyết định nhân sự cho một nhân viên trong kỳ lương.
     * Đầu vào / Annotation: {@code employeeId} mã nhân viên, {@code periodId} mã kỳ lương; {@code @Transactional} giữ khóa cập nhật trong suốt giao dịch.
     * Xử lý & Kết quả: Khóa nhân viên, kiểm tra kỳ lương hợp lệ không chồng lấn, lọc quyết định {@code DA_DUYET}, cộng dồn ADD/DEDUCT và trả về {@code DecisionPayrollResult}.
     *
     * @param employeeId mã nhân viên cần tổng hợp
     * @param periodId mã kỳ lương
     * @return kết quả chi tiết các dòng quyết định và tổng tiền cộng/trừ trong kỳ
     */
    @Transactional
    public DecisionPayrollResult getForPeriod(Long employeeId, Long periodId) {
        // Khóa bản ghi nhân viên (FOR UPDATE) để tránh xung đột dữ liệu khi tổng hợp lương
        employees.findByIdForUpdate(employeeId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không có nhân viên"));
        var period = periods.get(periodId);
        // Ràng buộc kỳ lương hợp lệ không quá 366 ngày và ngày kết thúc không nhỏ hơn ngày bắt đầu
        if (period.to().isBefore(period.from()) || ChronoUnit.DAYS.between(period.from(), period.to()) > 365)
            throw conflict("Kỳ phải từ 1 đến 366 ngày");
        // Truy vấn kiểm tra có kỳ lương nào giao nhau với kỳ hiện tại để tránh phân bổ trùng quyết định
        Long overlap = jdbc.queryForObject("""
                select count_big(*) from dbo.payroll_periods
                where period_id<>? and period_start<=? and period_end>=?
                """, Long.class, periodId, Date.valueOf(period.to()), Date.valueOf(period.from()));
        if (overlap == null || overlap > 0)
            throw conflict("Kỳ lương giao nhau; chưa thể phân bổ quyết định duy nhất");
        var rows = decisions.findPayrollCandidates(employeeId, DecisionApprovalStatus.DA_DUYET,
                DecisionPayrollEffect.NONE, period.from(), period.to());
        // Nếu có quyết định tác động lương thì bắt buộc chính sách lương đã được xác nhận
        if (!rows.isEmpty())
            policy.requireConfirmed();
        BigDecimal add = BigDecimal.ZERO, deduct = BigDecimal.ZERO;
        List<DecisionPayrollLine> lines = new ArrayList<>();
        Set<Long> ids = new HashSet<>();
        for (var d : rows) {
            // Xác thực quy tắc quyết định, trạng thái đã duyệt, phạm vi ngày áp dụng và chống lặp ID
            DecisionRules.validate(d.getDecisionType(), d.getPayrollEffect(), d.getDisciplineForm(), d.getViolationDate(), d.getSalaryIncreaseDelayMonths());
            if (d.getApprovalStatus() != DecisionApprovalStatus.DA_DUYET ||
                    !employeeId.equals(d.getEmployee().getEmployeeId()) ||
                    d.getPayrollEffect() == null || d.getPayrollEffect() == DecisionPayrollEffect.NONE ||
                    d.getAmount() == null || d.getAmount().signum() <= 0 || d.getApplyDate() == null ||
                    d.getApplyDate().isBefore(period.from()) || d.getApplyDate().isAfter(period.to()) ||
                    !ids.add(d.getDecisionId()))
                throw conflict("Nguồn quyết định sai phạm vi hoặc bị lặp");
            // Cộng dồn số tiền vào nhóm cộng lương (ADD) hoặc khấu trừ lương (DEDUCT)
            if (d.getPayrollEffect() == DecisionPayrollEffect.ADD)
                add = add.add(d.getAmount());
            else
                deduct = deduct.add(d.getAmount());
            lines.add(new DecisionPayrollLine("employee_decisions/" + d.getDecisionId(), d.getDecisionId(),
                    d.getDecisionNumber(), d.getDecisionType(), d.getApplyDate(), d.getPayrollEffect(), d.getAmount()));
        }
        return new DecisionPayrollResult(employeeId, periodId, period.from(), period.to(), List.copyOf(lines),
                add, deduct, add.subtract(deduct), policy.version(), deduct);
    }

    /**
     * Chức năng: Tạo ngoại lệ nghiệp vụ với mã trạng thái {@code 409 Conflict}.
     *
     * @param m thông báo lỗi xung đột nghiệp vụ
     * @return đối tượng {@code BusinessException}
     */
    private BusinessException conflict(String m) {
        return new BusinessException(HttpStatus.CONFLICT, m);
    }
}
