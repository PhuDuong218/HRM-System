package com.hrm.controller;

import com.hrm.dto.AdjustmentBatchRequestDTO;
import com.hrm.dto.CreateDraftBatchRequestDTO;
import com.hrm.dto.PayrollBatchDTO;
import com.hrm.dto.PayrollDetailViewDTO;
import com.hrm.dto.PayrollEnhancementDTOs.DepartmentPayrollCostDTO;
import com.hrm.dto.PayrollEnhancementDTOs.EmployeePayrollHistoryItemDTO;
import com.hrm.dto.PayrollEnhancementDTOs.EmployeePayrollWorkDetailDTO;
import com.hrm.dto.PayrollEnhancementDTOs.PayrollReadinessReportDTO;
import com.hrm.dto.PayrollEnhancementDTOs.PeriodAllowanceOverviewDTO;
import com.hrm.exception.BusinessException;
import com.hrm.model.Employee;
import com.hrm.model.PayrollBatch;
import com.hrm.model.PayrollDetail;
import com.hrm.model.PayrollLine;
import com.hrm.model.PayrollPeriod;
import com.hrm.repository.EmployeeRepository;
import com.hrm.repository.PayrollBatchRepository;
import com.hrm.repository.PayrollDetailRepository;
import com.hrm.repository.PayrollLineRepository;
import com.hrm.repository.PayrollPeriodRepository;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.DraftPayrollService;
import com.hrm.service.PayrollBatchService;
import com.hrm.service.PayrollExecutionService;
import com.hrm.service.PayrollReadinessGuard;
import com.hrm.service.PersonnelScopeService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Controller REST quản lý toàn bộ vòng đời của các đợt tính lương (tạo nháp, tính toán, khóa/chốt, công bố, điều chỉnh và tra cứu chi tiết).
 * Đường dẫn gốc: {@code /payroll-batches} hoặc {@code /api/payroll-batches}.
 * Mặc định {@code @PreAuthorize} yêu cầu vai trò {@code ADMIN} hoặc {@code HR} kèm quyền {@code PAYROLL_MANAGE}.
 */
@RestController
@RequestMapping({ "/payroll-batches", "/api/payroll-batches" })
@PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAuthority('PAYROLL_MANAGE')")
public class PayrollBatchController {

    private final EmployeeRepository employeeRepository;
    private final PayrollBatchService batchService;
    private final DraftPayrollService draftPayroll;
    private final PayrollExecutionService executionService;
    private final PayrollDetailRepository detailRepository;
    private final PayrollLineRepository lineRepository;
    private final PersonnelScopeService personnelScope;

    @Autowired(required = false)
    private PayrollBatchRepository batchRepository;

    @Autowired(required = false)
    private PayrollPeriodRepository periodRepository;

    @Autowired(required = false)
    private PayrollReadinessGuard readinessGuard;

    @Autowired(required = false)
    private JdbcTemplate jdbc;

    /**
     * Khởi tạo controller chính dùng cho Spring tiêm đầy đủ các Service và Repository bắt buộc qua {@code @Autowired}.
     */
    @Autowired
    public PayrollBatchController(PayrollBatchService batchService,
            DraftPayrollService draftPayroll,
            PayrollExecutionService executionService,
            PayrollDetailRepository detailRepository,
            PayrollLineRepository lineRepository,
            PersonnelScopeService personnelScope,
            EmployeeRepository employeeRepository) {
        this.batchService = batchService;
        this.draftPayroll = draftPayroll;
        this.executionService = executionService;
        this.detailRepository = detailRepository;
        this.lineRepository = lineRepository;
        this.personnelScope = personnelScope;
        this.employeeRepository = employeeRepository;
    }

    /**
     * Constructor rút gọn phục vụ kiểm thử đơn vị (không truyền {@link PayrollExecutionService}).
     */
    public PayrollBatchController(PayrollBatchService batchService,
            DraftPayrollService draftPayroll,
            PayrollDetailRepository detailRepository,
            PayrollLineRepository lineRepository,
            PersonnelScopeService personnelScope,
            EmployeeRepository employeeRepository) {
        this(batchService, draftPayroll, null, detailRepository, lineRepository, personnelScope, employeeRepository);
    }

    /**
     * Chức năng: Lấy danh sách tất cả đợt tính lương trong hệ thống (GET /payroll-batches).
     * Phân quyền: {@code @PreAuthorize} cho phép {@code ADMIN} hoặc {@code HR} có quyền {@code PAYROLL_VIEW} hoặc {@code PAYROLL_MANAGE}.
     * Xử lý & Kết quả: Gọi {@code batchService.getAllBatches()} và trả về danh sách {@link PayrollBatchDTO}.
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAnyAuthority('PAYROLL_VIEW', 'PAYROLL_MANAGE')")
    public ResponseEntity<List<PayrollBatchDTO>> getAll() {
        return ResponseEntity.ok(batchService.getAllBatches());
    }

    /**
     * Chức năng: Lấy danh sách các đợt tính lương thuộc một kỳ lương cụ thể (GET /period/{periodId} hoặc /periods/{periodId}/batches).
     * Đầu vào & Phân quyền: {@code @PathVariable Long periodId} là ID kỳ lương; cho phép {@code ADMIN}/{@code HR} có quyền xem hoặc quản lý lương.
     * Xử lý & Kết quả: Gọi {@code batchService.getBatchesByPeriod(periodId)} và trả về danh sách {@link PayrollBatchDTO}.
     */
    @GetMapping({ "/period/{periodId}", "/periods/{periodId}/batches" })
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAnyAuthority('PAYROLL_VIEW', 'PAYROLL_MANAGE')")
    public ResponseEntity<List<PayrollBatchDTO>> getByPeriod(@PathVariable Long periodId) {
        return ResponseEntity.ok(batchService.getBatchesByPeriod(periodId));
    }

    /**
     * Chức năng: Lấy đợt tính lương có phiên bản mới nhất của một kỳ lương (GET /period/{periodId}/current).
     * Đầu vào & Phân quyền: {@code @PathVariable Long periodId}; yêu cầu vai trò {@code ADMIN}/{@code HR} có quyền xem hoặc quản lý lương.
     * Xử lý & Kết quả: Lấy danh sách đợt lương qua {@code batchService.getBatchesByPeriod(periodId)}, chọn bản ghi có {@code versionNo} lớn nhất (trả 404 nếu rỗng).
     */
    // Tra cứu đợt lương mới nhất của kỳ đang chọn
    @GetMapping("/period/{periodId}/current")
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAnyAuthority('PAYROLL_VIEW', 'PAYROLL_MANAGE')")
    public ResponseEntity<PayrollBatchDTO> getCurrentBatch(@PathVariable Long periodId) {
        List<PayrollBatchDTO> list = batchService.getBatchesByPeriod(periodId);
        // Trả về 404 Not Found nếu kỳ lương này chưa có đợt lương nào được tạo
        if (list == null || list.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        PayrollBatchDTO current = list.stream()
                .max(Comparator.comparingInt(b -> b.getVersionNo()))
                .orElse(list.get(0));
        return ResponseEntity.ok(current);
    }

    /**
     * Chức năng: Xem chi tiết dữ liệu chấm công minh chứng của một nhân viên trong đợt lương (GET /{batchId}/employees/{employeeId}/work-details).
     * Đầu vào & Phân quyền: {@code @PathVariable batchId, employeeId}; cho phép {@code ADMIN}/{@code HR} có quyền xem hoặc quản lý lương.
     * Xử lý & Kết quả: Gọi {@code executionService.getEmployeeWorkDetails(batchId, employeeId)} để trả về chi tiết giờ làm, đi trễ, OT.
     */
    // 1. Xem chi tiết minh chứng ngày công (check-in, check-out, số giờ làm, đi trễ, lý do) của nhân viên
    @GetMapping("/{batchId}/employees/{employeeId}/work-details")
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAnyAuthority('PAYROLL_VIEW', 'PAYROLL_MANAGE')")
    public EmployeePayrollWorkDetailDTO getEmployeeWorkDetails(
            @PathVariable Long batchId,
            @PathVariable Long employeeId) {
        return executionService.getEmployeeWorkDetails(batchId, employeeId);
    }

    /**
     * Chức năng: Xem tổng hợp các khoản phụ cấp của kỳ lương và thống kê theo phòng ban (GET /periods/{periodId}/allowances).
     * Đầu vào & Phân quyền: {@code @PathVariable periodId}, {@code @RequestParam(required = false) departmentId} để lọc phòng ban; yêu cầu quyền xem/quản lý lương.
     * Xử lý & Kết quả: Gọi {@code executionService.getPeriodAllowances(periodId, departmentId)} và trả về {@link PeriodAllowanceOverviewDTO}.
     */
    // 2. Xem danh sách phụ cấp của tháng đó & tổng hợp theo phòng ban
    @GetMapping("/periods/{periodId}/allowances")
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAnyAuthority('PAYROLL_VIEW', 'PAYROLL_MANAGE')")
    public PeriodAllowanceOverviewDTO getPeriodAllowances(
            @PathVariable Long periodId,
            @RequestParam(required = false) Long departmentId) {
        return executionService.getPeriodAllowances(periodId, departmentId);
    }

    /**
     * Chức năng: Tra cứu và lọc lịch sử lương của nhân viên qua nhiều kỳ lương (GET /history/employees).
     * Đầu vào & Phân quyền: Các {@code @RequestParam(required = false)} gồm {@code employeeId}, {@code departmentId}, {@code keyword}, {@code status}; yêu cầu quyền xem/quản lý lương.
     * Xử lý & Kết quả: Gọi {@code executionService.getEmployeePayrollHistory(...)} và trả về danh sách {@link EmployeePayrollHistoryItemDTO}.
     */
    // 3. Bộ lọc & lịch sử lương nhân viên qua các kỳ
    @GetMapping("/history/employees")
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAnyAuthority('PAYROLL_VIEW', 'PAYROLL_MANAGE')")
    public List<EmployeePayrollHistoryItemDTO> getEmployeePayrollHistory(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status) {
        return executionService.getEmployeePayrollHistory(employeeId, departmentId, keyword, status);
    }

    /**
     * Chức năng: Thống kê tổng chi phí tiền lương phân bổ theo từng phòng ban trong kỳ (GET /periods/{periodId}/department-costs).
     * Đầu vào & Phân quyền: {@code @PathVariable Long periodId}; yêu cầu {@code ADMIN}/{@code HR} có quyền xem hoặc quản lý lương.
     * Xử lý & Kết quả: Gọi {@code executionService.getDepartmentCostSummary(periodId)} và trả về danh sách {@link DepartmentPayrollCostDTO}.
     */
    // 4. Thống kê chi phí tiền lương theo phòng ban trong kỳ
    @GetMapping("/periods/{periodId}/department-costs")
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAnyAuthority('PAYROLL_VIEW', 'PAYROLL_MANAGE')")
    public List<DepartmentPayrollCostDTO> getDepartmentCostSummary(@PathVariable Long periodId) {
        return executionService.getDepartmentCostSummary(periodId);
    }

    /**
     * Chức năng: Kiểm tra điều kiện sẵn sàng trước khi tính hoặc chốt lương cho một đợt lương (GET /{batchId}/readiness).
     * Đầu vào & Phân quyền: {@code @PathVariable Long batchId}; yêu cầu {@code ADMIN}/{@code HR} có quyền xem hoặc quản lý lương.
     * Xử lý & Kết quả: Tìm {@link PayrollBatch} và {@link PayrollPeriod} tương ứng (ném {@link BusinessException} 404 nếu thiếu), sau đó gọi {@code readinessGuard.inspect(batch, period)}.
     */
    // 5. Kiểm tra điều kiện sẵn sàng tính/chốt lương (liệt kê rõ nhân viên & mã đơn vướng mắc)
    @GetMapping("/{batchId}/readiness")
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAnyAuthority('PAYROLL_VIEW', 'PAYROLL_MANAGE')")
    public PayrollReadinessReportDTO checkBatchReadiness(@PathVariable Long batchId) {
        PayrollBatch batch = batchRepository.findById(batchId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy đợt lương #" + batchId));
        PayrollPeriod period = periodRepository.findById(batch.getPeriodId())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND,
                        "Không tìm thấy kỳ lương #" + batch.getPeriodId()));
        return readinessGuard.inspect(batch, period);
    }

    /**
     * Chức năng: Tạo mới một đợt lương ở trạng thái NHÁP cho kỳ lương (POST /payroll-batches/draft).
     * Đầu vào: {@code @Valid @RequestBody CreateDraftBatchRequestDTO request} chứa thông tin kỳ lương và ghi chú khởi tạo.
     * Xử lý & Kết quả: Gọi {@code batchService.createDraftBatch(request)} và trả về {@link PayrollBatchDTO} với HTTP 201 Created.
     */
    @PostMapping("/draft")
    public ResponseEntity<PayrollBatchDTO> createDraft(@Valid @RequestBody CreateDraftBatchRequestDTO request) {
        PayrollBatchDTO created = batchService.createDraftBatch(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Chức năng: Hàm nạp chồng hỗ trợ gọi tính lương ở chế độ chuẩn ({@code forceDemo = false}).
     * Phân quyền: {@code @PreAuthorize("hasRole('ADMIN') and hasAuthority('PAYROLL_MANAGE')")} chỉ cho phép Admin thực hiện.
     */
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('PAYROLL_MANAGE')")
    public ResponseEntity<String> calculatePayroll(Long batchId) {
        return calculatePayroll(batchId, false);
    }

    /**
     * Chức năng: Chạy tính toán bảng lương cho toàn bộ nhân viên trong đợt lương (POST /{batchId}/calculate).
     * Đầu vào & Phân quyền: {@code @PathVariable batchId}, {@code @RequestParam forceDemo} (mặc định false); chỉ {@code ADMIN} có quyền {@code PAYROLL_MANAGE}.
     * Xử lý & Kết quả: Ưu tiên gọi {@code executionService.calculateBatch(batchId, forceDemo)}, nếu chưa tiêm service mới thì fallback sang {@code draftPayroll.calculate(batchId)}.
     */
    @PostMapping("/{batchId}/calculate")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('PAYROLL_MANAGE')")
    public ResponseEntity<String> calculatePayroll(
            @PathVariable Long batchId,
            @RequestParam(required = false, defaultValue = "false") boolean forceDemo) {
        // Ưu tiên dùng engine tính lương mới; chỉ fallback sang DraftPayrollService trong ngữ cảnh test không tiêm executionService
        if (executionService != null) {
            return ResponseEntity.ok(executionService.calculateBatch(batchId, forceDemo));
        }
        return ResponseEntity.ok(draftPayroll.calculate(batchId));
    }

    /**
     * Chức năng: Hàm nạp chồng hỗ trợ khóa/chốt đợt lương ở chế độ chuẩn ({@code forceDemo = false}).
     * Phân quyền: Chỉ {@code ADMIN} có quyền {@code PAYROLL_MANAGE}.
     */
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('PAYROLL_MANAGE')")
    public ResponseEntity<PayrollBatchDTO> lockBatch(Long batchId, Long actorAccountId) {
        return lockBatch(batchId, actorAccountId, false);
    }

    /**
     * Chức năng: Khóa (chốt) đợt tính lương để ngăn chỉnh sửa trước khi công bố (POST /{batchId}/lock).
     * Đầu vào & Phân quyền: {@code @PathVariable batchId}, {@code @RequestParam forceDemo}; chỉ {@code ADMIN} có quyền {@code PAYROLL_MANAGE}.
     * Xử lý & Kết quả: Lấy ID người thực hiện từ phiên đăng nhập qua {@code currentActorAccountId()} và gọi {@code batchService.lockBatch(...)}.
     */
    @PostMapping("/{batchId}/lock")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('PAYROLL_MANAGE')")
    public ResponseEntity<PayrollBatchDTO> lockBatch(
            @PathVariable Long batchId,
            @RequestParam(required = false) Long actorAccountId,
            @RequestParam(required = false, defaultValue = "false") boolean forceDemo) {
        // Chế độ forceDemo cho phép bỏ qua một số ràng buộc kiểm tra để phục vụ trình diễn
        if (forceDemo) {
            return ResponseEntity.ok(batchService.lockBatch(batchId, currentActorAccountId(), true));
        }
        return ResponseEntity.ok(batchService.lockBatch(batchId, currentActorAccountId()));
    }

    /**
     * Chức năng: Công bố bảng lương chính thức và tự động phát hành phiếu lương cho nhân viên (POST /{batchId}/publish).
     * Đầu vào & Phân quyền: {@code @PathVariable batchId}; chỉ {@code ADMIN} có quyền {@code PAYROLL_MANAGE}.
     * Xử lý & Kết quả: Lấy tài khoản đang đăng nhập qua {@code currentActorAccountId()} và gọi {@code batchService.publishBatch(...)}.
     */
    // P-12 & P-14: Công bố bảng lương và tự động phát hành phiếu lương
    @PostMapping("/{batchId}/publish")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('PAYROLL_MANAGE')")
    public ResponseEntity<PayrollBatchDTO> publishBatch(@PathVariable Long batchId,
            @RequestParam(required = false) Long actorAccountId) {
        return ResponseEntity.ok(batchService.publishBatch(batchId, currentActorAccountId()));
    }

    /**
     * Chức năng: Tạo phiên bản đợt lương điều chỉnh từ đợt lương cũ kèm lý do giải trình (POST /{batchId}/adjust).
     * Đầu vào & Phân quyền: {@code @PathVariable batchId}, {@code @Valid @RequestBody AdjustmentBatchRequestDTO request}; chỉ {@code ADMIN} có quyền {@code PAYROLL_MANAGE}.
     * Xử lý & Kết quả: Gọi {@code batchService.createAdjustmentBatch(batchId, request)} và trả về HTTP 201 Created.
     */
    // P-13: Tạo phiên bản điều chỉnh có lý do
    @PostMapping("/{batchId}/adjust")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('PAYROLL_MANAGE')")
    public ResponseEntity<PayrollBatchDTO> createAdjustment(@PathVariable Long batchId,
            @Valid @RequestBody AdjustmentBatchRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(batchService.createAdjustmentBatch(batchId, request));
    }

    /**
     * Chức năng: Lấy toàn bộ bảng chi tiết lương của từng nhân viên trong đợt lương (GET /{batchId}/details).
     * Đầu vào & Phân quyền: {@code @PathVariable Long batchId}; cho phép {@code ADMIN} hoặc {@code HR} có quyền {@code PAYROLL_VIEW} hoặc {@code PAYROLL_MANAGE} (HR bị giới hạn theo phạm vi nhân sự quản lý).
     * Xử lý & Kết quả: Tự động tính nháp nếu đợt lương NHÁP chưa có dữ liệu, tổng hợp các khoản thu nhập/khấu trừ, phòng ban, lương cơ bản, phiếu lương và danh sách nhân viên thiếu/chờ tính, sắp xếp theo mã nhân viên.
     */
    @GetMapping("/{batchId}/details")
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAnyAuthority('PAYROLL_VIEW', 'PAYROLL_MANAGE')")
    public ResponseEntity<List<PayrollDetailViewDTO>> getBatchDetails(@PathVariable Long batchId) {
        // Nếu đợt lương ở trạng thái NHÁP và chưa có dòng lương nào, tự động chạy tính nháp để có dữ liệu hiển thị và nâng cấp batch cũ nếu cần
        if (executionService != null && jdbc != null && batchRepository != null) {
            PayrollBatch currentBatch = batchRepository.findById(batchId).orElse(null);
            if (currentBatch != null && currentBatch.getStatus() == com.hrm.enums.BatchStatus.NHAP) {
                Integer lineCount = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM dbo.payroll_lines pl
                    JOIN dbo.payroll_details pd ON pd.payroll_detail_id = pl.payroll_detail_id
                    WHERE pd.batch_id = ?
                """, Integer.class, batchId);
                if (lineCount != null && lineCount == 0) {
                    try {
                        executionService.calculateBatch(batchId, true);
                    } catch (Exception ignored) {
                    }
                }
            }
            executionService.upgradeLegacyBatchIfNeeded(batchId);
        }
        List<PayrollDetail> details = detailRepository.findByBatchId(batchId);
        boolean provisional = !details.isEmpty() && detailRepository.hasProvisionalDraft(batchId);
        List<PayrollDetailViewDTO> result = new ArrayList<>();
        // Giới hạn danh sách nhân viên được phép xem nếu tài khoản hiện tại thuộc vai trò HR
        Set<Long> allowedEmployees = PersonnelScopeService.isHr() ? new HashSet<>(personnelScope.employees()) : null;

        // Xác định tập nhân viên thiếu thông tin lương hợp đồng hoặc đã chốt công nhưng chưa được tính dòng lương
        Set<Long> missingSalaryIds = new LinkedHashSet<>(detailRepository.findEmployeesMissingSalary(batchId));
        if (allowedEmployees != null) {
            missingSalaryIds.retainAll(allowedEmployees);
        }

        Set<Long> pendingIds = new LinkedHashSet<>(detailRepository.findDraftEmployeesWithConfirmedAttendance(batchId));
        pendingIds.addAll(missingSalaryIds);
        if (allowedEmployees != null) {
            pendingIds.retainAll(allowedEmployees);
        }

        Set<Long> empIds = new HashSet<>(pendingIds);
        details.forEach(detail -> empIds.add(detail.getEmployeeId()));
        Map<Long, Employee> employeeMap = new HashMap<>();
        for (Employee emp : employeeRepository.findAllById(empIds)) {
            if (emp != null && emp.getEmployeeId() != null) {
                employeeMap.put(emp.getEmployeeId(), emp);
            }
        }

        // Tải thêm thông tin phòng ban, lương cơ bản và payslip_id từ CSDL (nếu có JdbcTemplate)
        Map<Long, String> deptByEmp = new HashMap<>();
        Map<Long, BigDecimal> baseSalaryByEmp = new HashMap<>();
        Map<Long, Long> payslipByDetail = new HashMap<>();
        if (jdbc != null && batchRepository != null && periodRepository != null) {
            PayrollBatch batch = batchRepository.findById(batchId).orElse(null);
            PayrollPeriod period = (batch != null) ? periodRepository.findById(batch.getPeriodId()).orElse(null) : null;
            LocalDate pStart = period != null ? period.getPeriodStart() : LocalDate.now().withDayOfMonth(1);
            LocalDate pEnd = period != null ? period.getPeriodEnd() : LocalDate.now();

            // Truy vấn SQL lấy phòng ban hiệu lực và mức lương cơ bản theo khoảng thời gian kỳ lương của từng nhân viên
            jdbc.query("""
                SELECT e.employee_id,
                       COALESCE(d.department_name, N'Chưa phân công') AS dept_name,
                       st.base_salary
                FROM dbo.employees e
                OUTER APPLY (
                    SELECT TOP 1 a.department_id
                    FROM dbo.employee_assignments a
                    WHERE a.employee_id = e.employee_id
                      AND a.effective_from <= ? AND (a.effective_to IS NULL OR a.effective_to > ?)
                    ORDER BY a.effective_from DESC, a.assignment_id DESC
                ) a
                LEFT JOIN dbo.departments d ON d.department_id = a.department_id
                OUTER APPLY (
                    SELECT TOP 1 t.base_salary
                    FROM dbo.contracts c
                    JOIN dbo.contract_salary_terms t ON t.contract_id = c.contract_id
                    WHERE c.employee_id = e.employee_id
                      AND c.status IN ('DA_KY', 'DA_KET_THUC', 'HET_HAN')
                      AND t.effective_from <= ? AND (t.effective_to IS NULL OR t.effective_to >= ?)
                    ORDER BY t.effective_from DESC, t.salary_term_id DESC
                ) st
            """, rs -> {
                long eid = rs.getLong("employee_id");
                deptByEmp.put(eid, rs.getString("dept_name"));
                BigDecimal bs = rs.getBigDecimal("base_salary");
                if (bs != null) {
                    baseSalaryByEmp.put(eid, bs);
                }
            }, pEnd, pStart, pEnd, pStart);

            jdbc.query("""
                SELECT ps.payroll_detail_id, ps.payslip_id
                FROM dbo.payslips ps
                JOIN dbo.payroll_details pd ON pd.payroll_detail_id = ps.payroll_detail_id
                WHERE pd.batch_id = ?
            """, rs -> {
                payslipByDetail.put(rs.getLong("payroll_detail_id"), rs.getLong("payslip_id"));
            }, batchId);
        }

        List<Long> allDetailIds = new ArrayList<>(details.size());
        for (PayrollDetail pd : details) {
            if (pd.getPayrollDetailId() != null) {
                allDetailIds.add(pd.getPayrollDetailId());
            }
        }
        Map<Long, List<PayrollLine>> linesByDetailId = new HashMap<>();
        if (!allDetailIds.isEmpty()) {
            for (PayrollLine pl : lineRepository.findByPayrollDetailIdInOrderByPayrollDetailIdAscLineNoAsc(allDetailIds)) {
                if (pl != null && pl.getPayrollDetailId() != null) {
                    linesByDetailId.computeIfAbsent(pl.getPayrollDetailId(), k -> new ArrayList<>()).add(pl);
                }
            }
        }

        // Duyệt từng chi tiết lương: lọc theo phạm vi HR, bỏ qua bản ghi trống của nhân viên chờ tính và cộng dồn Gross/Deduction/Net
        for (PayrollDetail d : details) {
            if (allowedEmployees != null && !allowedEmployees.contains(d.getEmployeeId())) {
                continue;
            }

            List<PayrollLine> lines = linesByDetailId.getOrDefault(d.getPayrollDetailId(), List.of());
            if (lines.isEmpty() && missingSalaryIds.contains(d.getEmployeeId())) {
                continue;
            }
            if (lines.isEmpty() && pendingIds.contains(d.getEmployeeId())) {
                continue;
            }
            pendingIds.remove(d.getEmployeeId());

            PayrollDetailViewDTO dto = new PayrollDetailViewDTO();
            dto.setPayrollDetailId(d.getPayrollDetailId());
            dto.setEmployeeId(d.getEmployeeId());

            Employee employee = employeeMap.get(d.getEmployeeId());
            dto.setEmployeeName(employee != null ? employee.getFullName() : "Nhân viên #" + d.getEmployeeId());
            if (employee != null) {
                dto.setEmployeeCode(employee.getEmployeeCode());
            }
            dto.setDepartmentName(deptByEmp.getOrDefault(d.getEmployeeId(), "Chưa phân công"));
            dto.setBaseSalary(baseSalaryByEmp.get(d.getEmployeeId()));
            dto.setPayslipId(payslipByDetail.get(d.getPayrollDetailId()));

            BigDecimal gross = BigDecimal.ZERO;
            BigDecimal deduct = BigDecimal.ZERO;
            BigDecimal workDays = null;
            List<PayrollDetailViewDTO.PayrollLineDTO> lineDTOs = new ArrayList<>();

            for (PayrollLine l : lines) {
                if (l.getAmount() == null || l.getAmount().signum() == 0) {
                    continue;
                }
                if ("LUONG_CONG".equalsIgnoreCase(l.getComponentCodeSnapshot()) && l.getQuantity() != null) {
                    workDays = l.getQuantity();
                }
                lineDTOs.add(new PayrollDetailViewDTO.PayrollLineDTO(
                        l.getComponentCodeSnapshot(),
                        l.getComponentNameSnapshot(),
                        l.getDirectionSnapshot(),
                        l.getAmount(),
                        l.getExplanation()));

                if ("DEDUCT".equalsIgnoreCase(l.getDirectionSnapshot())) {
                    deduct = deduct.add(l.getAmount());
                } else {
                    gross = gross.add(l.getAmount());
                }
            }

            for (var line : lineDTOs) {
                line.describeDeductionShare(gross);
            }

            dto.setWorkDays(workDays);
            dto.setTotalGross(gross);
            dto.setTotalDeduction(deduct);
            dto.setNetSalary(gross.subtract(deduct));
            dto.setLines(lineDTOs);
            dto.setProvisional(provisional);
            result.add(dto);
        }

        // Bổ sung các nhân viên đủ điều kiện chấm công hoặc thiếu hợp đồng lương nhưng chưa có dòng lương vào kết quả để HR/Admin theo dõi
        for (Long employeeId : pendingIds) {
            Employee employee = employeeMap.get(employeeId);
            if (employee == null) {
                continue;
            }
            PayrollDetailViewDTO dto = new PayrollDetailViewDTO();
            dto.setEmployeeId(employeeId);
            dto.setEmployeeName(employee.getFullName());
            dto.setEmployeeCode(employee.getEmployeeCode());
            dto.setDepartmentName(deptByEmp.getOrDefault(employeeId, "Chưa phân công"));
            dto.setBaseSalary(baseSalaryByEmp.get(employeeId));
            dto.setMissingSalary(missingSalaryIds.contains(employeeId));
            dto.setLines(List.of());
            result.add(dto);
        }

        result.sort(Comparator.comparing(
                (PayrollDetailViewDTO dto) -> dto.getEmployeeCode() != null ? dto.getEmployeeCode() : "",
                Comparator.naturalOrder()));

        return ResponseEntity.ok(result);
    }

    /**
     * Chức năng: Trích xuất {@code accountId} của người dùng đang đăng nhập từ {@link SecurityContextHolder}.
     * Xử lý & Kết quả: Kiểm tra principal là {@link AuthenticatedAccount} hợp lệ; nếu không xác định được sẽ ném {@link AccessDeniedException}.
     */
    private Long currentActorAccountId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AuthenticatedAccount actor
                && actor.accountId() != null) {
            return actor.accountId();
        }
        // Chặn thao tác nếu phiên đăng nhập không chứa thông tin tài khoản hợp lệ
        throw new AccessDeniedException("Không xác định được người thực hiện từ phiên đăng nhập");
    }
}
