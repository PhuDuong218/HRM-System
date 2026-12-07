package com.hrm.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import com.hrm.dto.*;
import com.hrm.enums.EmploymentStatus;
import com.hrm.enums.AllowanceAmountType;
import com.hrm.exception.BusinessException;
import com.hrm.model.*;
import com.hrm.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service quản lý nghiệp vụ phụ cấp của nhân viên theo các khoảng thời gian hiệu lực.
 * @Service đánh dấu bean tầng nghiệp vụ; @Transactional(readOnly = true) mặc định chỉ đọc
 * để tối ưu truy vấn, các thao tác ghi dữ liệu sẽ ghi đè bằng @Transactional.
 */
/** Allowance periods include both effective dates. A null end means the period is open. */
@Service
@Transactional(readOnly = true)
public class EmployeeAllowanceService {
    private final EmployeeAllowanceRepository allowances;
    private final AllowanceTypeRepository types;
    private final EmployeeRepository employees;
    private final BusinessAuditService audit;
    private final PayrollHistoryGuard guard;
    private final Clock clock;
    @PersistenceContext
    private EntityManager em;
    private PayrollExecutionService payrollExecutionService;

    /**
     * Chức năng: Khởi tạo service với các repository, audit log, guard khóa kỳ lương và đồng hồ hệ thống.
     */
    public EmployeeAllowanceService(EmployeeAllowanceRepository allowances, AllowanceTypeRepository types,
            EmployeeRepository employees, BusinessAuditService audit, PayrollHistoryGuard guard, Clock clock) {
        this.allowances = allowances;
        this.types = types;
        this.employees = employees;
        this.audit = audit;
        this.guard = guard;
        this.clock = clock;
    }

    /**
     * Chức năng: Tiêm tùy chọn PayrollExecutionService theo cơ chế khởi tạo trễ (@Lazy) để tránh phụ thuộc vòng.
     */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    public void setPayrollExecutionService(PayrollExecutionService payrollExecutionService) {
        this.payrollExecutionService = payrollExecutionService;
    }

    /**
     * Chức năng: Lấy danh sách phụ cấp của nhân viên sắp xếp tăng dần theo ngày bắt đầu hiệu lực.
     * Đầu vào / Annotation: employeeId (ID nhân viên); @Transactional cho phép ghi vì có thể đồng bộ phụ cấp thâm niên.
     * Xử lý & Kết quả: Kiểm tra nhân viên tồn tại, đồng bộ phụ cấp thâm niên đến ngày hiện tại và trả về List<EmployeeAllowanceResponse>.
     */
    @Transactional
    public List<EmployeeAllowanceResponse> list(Long employeeId) {
        if (!employees.existsById(employeeId))
            throw missing();
        if (payrollExecutionService != null) {
            payrollExecutionService.ensureSeniorityAllowancesSynced(LocalDate.now(clock));
        }
        return allowances.findByEmployee_EmployeeIdOrderByEffectiveFromAsc(employeeId).stream().map(this::dto).toList();
    }

    /**
     * Chức năng: Lấy chi tiết một khoản phụ cấp đã gán cho nhân viên.
     * Đầu vào: employeeId (ID nhân viên), id (ID bản ghi phụ cấp).
     * Xử lý & Kết quả: Kiểm tra tồn tại qua require() và ánh xạ sang EmployeeAllowanceResponse.
     */
    public EmployeeAllowanceResponse get(Long employeeId, Long id) {
        return dto(require(employeeId, id));
    }

    /**
     * Chức năng: Gán mới một khoản phụ cấp cho nhân viên.
     * Đầu vào / Annotation: employeeId (ID nhân viên), r (dữ liệu phụ cấp cần gán); @Transactional mở giao dịch ghi.
     * Xử lý & Kết quả: Khóa nhân viên, kiểm tra hợp lệ nghiệp vụ và kỳ lương, lưu DB, ghi audit ALLOWANCE_ASSIGN và trả về DTO.
     */
    @Transactional
    public EmployeeAllowanceResponse create(Long employeeId, EmployeeAllowanceRequest r) {
        Employee employee = lockEmployee(employeeId);
        // Chỉ cho phép gán phụ cấp mới cho nhân viên đang làm việc
        if (employee.getEmploymentStatus() != EmploymentStatus.DANG_LAM)
            throw bad("Chỉ gán mới cho nhân viên đang làm");
        AllowanceType type = activeType(r.allowanceTypeId());
        validateDates(r);
        var amountType = validateAmountType(r, AllowanceAmountType.FIXED);
        noOverlap(employeeId, r, null);
        // Chặn thao tác nếu khoảng hiệu lực rơi vào kỳ lương đã chốt
        guard.assertMutable(employeeId, r.effectiveFrom(), r.effectiveTo());
        var a = new EmployeeAllowance();
        a.setEmployee(employee);
        a.setAllowanceType(type);
        apply(a, r, amountType);
        a.setCreatedAt(LocalDateTime.now(clock));
        allowances.saveAndFlush(a);
        var after = dto(a);
        audit.record("employee_allowances", a.getEmployeeAllowanceId(), "ALLOWANCE_ASSIGN", r.reason().trim(), null,
                after);
        return after;
    }

    /**
     * Chức năng: Cập nhật khoản phụ cấp chưa đến ngày hiệu lực (được lên lịch ở tương lai).
     * Đầu vào / Annotation: employeeId (ID nhân viên), id (ID phụ cấp), r (thông tin mới); @Transactional mở giao dịch ghi.
     * Xử lý & Kết quả: Khóa nhân viên, xác nhận khoảng cũ/mới đều ở tương lai và không chạm kỳ lương đã chốt, lưu DB và ghi audit ALLOWANCE_UPDATE.
     */
    @Transactional
    public EmployeeAllowanceResponse updateFuture(Long employeeId, Long id, EmployeeAllowanceRequest r) {
        lockEmployee(employeeId);
        var a = refresh(employeeId, id);
        assertFuture(a);
        // Ngày hiệu lực mới sau khi sửa cũng phải nằm ở tương lai
        if (!r.effectiveFrom().isAfter(LocalDate.now(clock)))
            throw bad("Bản sửa cũng phải ở tương lai");
        sameType(a, r);
        activeType(r.allowanceTypeId());
        validateDates(r);
        var amountType = validateAmountType(r, a.getAmountType());
        noOverlap(employeeId, r, id);
        guard.assertMutable(employeeId, a.getEffectiveFrom(), a.getEffectiveTo());
        guard.assertMutable(employeeId, r.effectiveFrom(), r.effectiveTo());
        var before = dto(a);
        apply(a, r, amountType);
        a.setUpdatedAt(LocalDateTime.now(clock));
        allowances.saveAndFlush(a);
        var after = dto(a);
        audit.record("employee_allowances", id, "ALLOWANCE_UPDATE", r.reason().trim(), before, after);
        return after;
    }

    /**
     * Chức năng: Xóa bỏ một khoản phụ cấp ở tương lai chưa bắt đầu hiệu lực.
     * Đầu vào / Annotation: employeeId (ID nhân viên), id (ID phụ cấp), reason (lý do xóa); @Transactional mở giao dịch ghi.
     * Xử lý & Kết quả: Khóa nhân viên, xác nhận bản ghi ở tương lai và lý do hợp lệ, sau đó gọi deleteAssignment().
     */
    @Transactional
    public void deleteFuture(Long employeeId, Long id, String reason) {
        lockEmployee(employeeId);
        var a = refresh(employeeId, id);
        assertFuture(a);
        validateReason(reason);
        deleteAssignment(a, reason);
    }

    /**
     * Chức năng: Hàm nội bộ xóa bản ghi phụ cấp sau khi kiểm tra không ảnh hưởng kỳ lương đã chốt.
     * Đầu vào: a (entity EmployeeAllowance), reason (lý do xóa).
     * Xử lý & Kết quả: Gọi guard.assertMutable(), xóa bản ghi qua repository và ghi audit ALLOWANCE_DELETE.
     */
    private void deleteAssignment(EmployeeAllowance a, String reason) {
        guard.assertMutable(a.getEmployee().getEmployeeId(), a.getEffectiveFrom(), a.getEffectiveTo());
        var before = dto(a);
        allowances.delete(a);
        allowances.flush();
        audit.record("employee_allowances", a.getEmployeeAllowanceId(), "ALLOWANCE_DELETE", reason.trim(), before, null);
    }

    /**
     * Chức năng: Đổi mức hoặc cách tính phụ cấp kể từ một ngày hiệu lực mới.
     * Đầu vào / Annotation: employeeId (ID nhân viên), id (ID bản ghi cũ), request (cấu hình phụ cấp mới); @Transactional mở giao dịch ghi.
     * Xử lý & Kết quả: Đóng khoảng cũ vào ngày trước effectiveFrom mới, tạo khoảng mới và ghi 2 log ALLOWANCE_CLOSE, ALLOWANCE_ASSIGN.
     */
    @Transactional
    public EmployeeAllowanceResponse changeFrom(Long employeeId, Long id, AllowanceChangeRequest request) {
        lockEmployee(employeeId);
        var old = refresh(employeeId, id);
        var r = request.newAllowance();
        sameType(old, r);
        activeType(r.allowanceTypeId());
        validateDates(r);
        var amountType = validateAmountType(r, old.getAmountType());
        // Không cho phép đổi mức hồi tố về quá khứ hoặc trước ngày bắt đầu của khoảng cũ
        if (r.effectiveFrom().isBefore(LocalDate.now(clock)) || !r.effectiveFrom().isAfter(old.getEffectiveFrom())) {
            throw bad("Ngày đổi phải từ hôm nay và sau ngày bắt đầu cũ");
        }
        if (!Objects.equals(r.effectiveTo(), old.getEffectiveTo()))
            throw bad("Giữ ngày cuối của khoảng cũ khi đổi mức");
        // Đóng khoảng cũ tại ngày liền trước ngày bắt đầu mức mới
        LocalDate end = r.effectiveFrom().minusDays(1);
        noOverlap(employeeId, r, id);
        guard.assertMutable(employeeId, r.effectiveFrom(), r.effectiveTo());
        var before = dto(old);
        old.setEffectiveTo(end);
        old.setUpdatedAt(LocalDateTime.now(clock));
        allowances.saveAndFlush(old);
        var fresh = new EmployeeAllowance();
        fresh.setEmployee(old.getEmployee());
        fresh.setAllowanceType(old.getAllowanceType());
        apply(fresh, r, amountType);
        fresh.setCreatedAt(LocalDateTime.now(clock));
        allowances.saveAndFlush(fresh);
        var after = dto(fresh);
        audit.record("employee_allowances", id, "ALLOWANCE_CLOSE", r.reason().trim(), before, dto(old));
        audit.record("employee_allowances", fresh.getEmployeeAllowanceId(), "ALLOWANCE_ASSIGN",
                "Thay mức từ ID=" + id + "; " + r.reason().trim(), null, after);
        return after;
    }

    /**
     * Chức năng: Ngừng hưởng phụ cấp kể từ ngày stopFrom (ngày stopFrom không còn tính phụ cấp).
     * Đầu vào / Annotation: employeeId (ID nhân viên), id (ID phụ cấp), r (ngày ngừng và lý do); @Transactional mở giao dịch ghi.
     * Xử lý & Kết quả: Kiểm tra không ngừng hồi tố và giữ tối thiểu 1 ngày hiệu lực, sau đó gọi endAssignment().
     */
    /** stopFrom is the first excluded day, so the previous day can equal effectiveFrom. */
    @Transactional
    public EmployeeAllowanceResponse endFrom(Long employeeId, Long id, AllowanceEndRequest r) {
        lockEmployee(employeeId);
        var a = refresh(employeeId, id);
        if (r.stopFrom().isBefore(LocalDate.now(clock)))
            throw bad("Không ngừng hưởng hồi tố");
        LocalDate end = r.stopFrom().minusDays(1);
        if (end.isBefore(a.getEffectiveFrom()))
            throw bad("Ngày ngừng phải sau ngày bắt đầu để giữ ít nhất một ngày hưởng phụ cấp");
        if (a.getEffectiveTo() != null && !end.isBefore(a.getEffectiveTo()))
            throw bad("Ngày ngừng phải rút ngắn khoảng cũ");
        return endAssignment(a, r.stopFrom(), r.reason());
    }

    /**
     * Chức năng: Ngừng toàn bộ các khoản phụ cấp còn hiệu lực từ ngày date trở đi (thường gọi khi nhân viên nghỉ việc).
     * Đầu vào / Annotation: employeeId (ID nhân viên), date (ngày ngừng), reason (lý do); Propagation.MANDATORY bắt buộc chạy trong transaction có sẵn.
     * Xử lý & Kết quả: Khóa nhân viên, đóng các khoản đang hưởng tại date - 1 và xóa các khoản lên lịch từ date trở đi.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void endAllFrom(Long employeeId, LocalDate date, String reason) {
        if (employeeId == null || date == null) {
            throw bad("Cần nhân viên và ngày ngừng hưởng phụ cấp");
        }
        validateReason(reason);
        lockEmployee(employeeId);
        var affected = allowances.findByEmployee_EmployeeIdOrderByEffectiveFromAsc(employeeId).stream()
                .filter(a -> a.getEffectiveTo() == null || !a.getEffectiveTo().isBefore(date))
                .toList();
        for (var assignment : affected) {
            if (assignment.getEffectiveFrom().isBefore(date)) {
                endAssignment(assignment, date, reason);
            } else {
                deleteAssignment(assignment, reason);
            }
        }
    }

    /**
     * Chức năng: Hàm nội bộ cập nhật ngày kết thúc phụ cấp thành stopFrom - 1 và ghi nhật ký.
     * Đầu vào: a (entity EmployeeAllowance), stopFrom (ngày bắt đầu ngừng hưởng), reason (lý do).
     * Xử lý & Kết quả: Kiểm tra khóa kỳ lương, lưu effectiveTo mới, ghi audit ALLOWANCE_END và trả về DTO.
     */
    private EmployeeAllowanceResponse endAssignment(EmployeeAllowance a, LocalDate stopFrom, String reason) {
        guard.assertMutable(a.getEmployee().getEmployeeId(), stopFrom, a.getEffectiveTo());
        var before = dto(a);
        a.setEffectiveTo(stopFrom.minusDays(1));
        a.setUpdatedAt(LocalDateTime.now(clock));
        allowances.saveAndFlush(a);
        var after = dto(a);
        audit.record("employee_allowances", a.getEmployeeAllowanceId(), "ALLOWANCE_END", reason.trim(), before, after);
        return after;
    }

    /**
     * Chức năng: Khóa bi quan (FOR UPDATE) bản ghi nhân viên trong DB để tránh xung đột xử lý đồng thời.
     */
    private Employee lockEmployee(Long id) {
        return employees.findByIdForUpdate(id).orElseThrow(this::missing);
    }

    /**
     * Chức năng: Khóa, nạp lại dữ liệu mới nhất và kiểm tra loại phụ cấp còn đang hoạt động.
     */
    private AllowanceType activeType(Long id) {
        var type = types.findByIdForUpdate(id).orElseThrow(this::missing);
        em.refresh(type);
        if (!Boolean.TRUE.equals(type.getIsActive()))
            throw bad("Loại phụ cấp đã ngừng dùng");
        return type;
    }

    /**
     * Chức năng: Tìm bản ghi phụ cấp theo ID và ID nhân viên sở hữu, không thấy thì ném lỗi 404.
     */
    private EmployeeAllowance require(Long employeeId, Long id) {
        return allowances.findByEmployeeAllowanceIdAndEmployee_EmployeeId(id, employeeId).orElseThrow(this::missing);
    }

    /**
     * Chức năng: Lấy bản ghi phụ cấp và gọi em.refresh để đồng bộ trạng thái mới nhất từ DB sau khi khóa.
     */
    private EmployeeAllowance refresh(Long employeeId, Long id) {
        var a = require(employeeId, id);
        em.refresh(a);
        return a;
    }

    /**
     * Chức năng: Đảm bảo không được thay đổi loại phụ cấp của bản ghi đã gán trước đó.
     */
    private void sameType(EmployeeAllowance a, EmployeeAllowanceRequest r) {
        if (!a.getAllowanceType().getAllowanceTypeId().equals(r.allowanceTypeId()))
            throw bad("Không đổi loại/nhân viên của bản đã gán");
    }

    /**
     * Chức năng: Chặn sửa/xóa trực tiếp nếu phụ cấp đã đến ngày hiệu lực (phải dùng changeFrom/endFrom).
     */
    private void assertFuture(EmployeeAllowance a) {
        if (!a.getEffectiveFrom().isAfter(LocalDate.now(clock)))
            throw bad("Không sửa/xóa bản đã hiệu lực; dùng change-from/end-from");
    }

    /**
     * Chức năng: Kiểm tra ngày kết thúc (nếu có) không được đứng trước ngày bắt đầu hiệu lực.
     */
    private void validateDates(EmployeeAllowanceRequest r) {
        if (r.effectiveTo() != null && r.effectiveTo().isBefore(r.effectiveFrom()))
            throw bad("Ngày kết thúc phải từ ngày bắt đầu trở đi.");
    }

    /**
     * Chức năng: Kiểm tra lý do thao tác không được để trống và tối đa 500 ký tự.
     */
    private void validateReason(String r) {
        if (r == null || r.isBlank() || r.length() > 500)
            throw bad("Cần lý do <=500 ký tự");
    }

    /**
     * Chức năng: Kiểm tra khoảng thời gian mới không bị trùng với khoản phụ cấp cùng loại của nhân viên.
     */
    private void noOverlap(Long employeeId, EmployeeAllowanceRequest r, Long exceptId) {
        if (allowances.countOverlapping(employeeId, r.allowanceTypeId(), r.effectiveFrom(), r.effectiveTo(),
                exceptId) > 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "Trùng khoảng phụ cấp cùng loại");
        }
    }

    /**
     * Chức năng: Xác thực kiểu tính phụ cấp (cố định hoặc % lương cơ bản) và giới hạn tỷ lệ trong khoảng 0-100%.
     */
    private AllowanceAmountType validateAmountType(EmployeeAllowanceRequest request, AllowanceAmountType currentType) {
        if (request.amountType() == null && currentType == AllowanceAmountType.PERCENT_BASE_SALARY)
            throw bad("Cần gửi amountType khi sửa hoặc đổi mức phụ cấp theo phần trăm");
        var amountType = request.amountType() == null ? AllowanceAmountType.FIXED : request.amountType();
        if (amountType == AllowanceAmountType.PERCENT_BASE_SALARY
                && (request.amount() == null || request.amount().signum() < 0
                    || request.amount().compareTo(new BigDecimal("100")) > 0))
            throw bad("Tỷ lệ phụ cấp phải từ 0 đến 100%");
        return amountType;
    }

    /**
     * Chức năng: Ánh xạ các thông tin hiệu lực, số tiền và ghi chú từ request vào entity EmployeeAllowance.
     */
    private void apply(EmployeeAllowance a, EmployeeAllowanceRequest r, AllowanceAmountType amountType) {
        a.setEffectiveFrom(r.effectiveFrom());
        a.setEffectiveTo(r.effectiveTo());
        a.setCalculationBasis(r.calculationBasis());
        a.setAmount(r.amount());
        a.setAmountType(amountType);
        a.setConditionNote(r.conditionNote());
    }

    /**
     * Chức năng: Chuyển đổi entity EmployeeAllowance sang DTO EmployeeAllowanceResponse trả về API.
     */
    private EmployeeAllowanceResponse dto(EmployeeAllowance a) {
        return new EmployeeAllowanceResponse(a.getEmployeeAllowanceId(), a.getEmployee().getEmployeeId(),
                a.getAllowanceType().getAllowanceTypeId(), a.getAllowanceType().getTypeCode(),
                a.getAllowanceType().getTypeName(),
                a.getEffectiveFrom(), a.getEffectiveTo(), a.getCalculationBasis(), a.getAmount(), a.getConditionNote(),
                a.getAmountType());
    }

    /**
     * Chức năng: Tạo ngoại lệ BusinessException mã 404 khi không tìm thấy nhân viên, loại hoặc bản ghi phụ cấp.
     */
    private BusinessException missing() {
        return new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên/loại/khoản phụ cấp phù hợp");
    }

    /**
     * Chức năng: Tạo ngoại lệ BusinessException mã 400 kèm thông điệp lỗi nghiệp vụ.
     */
    private BusinessException bad(String m) {
        return new BusinessException(HttpStatus.BAD_REQUEST, m);
    }
}
