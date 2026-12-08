package com.hrm.service;

import java.time.*;
import java.math.BigDecimal;
import java.util.Objects;
import com.hrm.dto.*;
import com.hrm.enums.*;
import com.hrm.exception.BusinessException;
import com.hrm.model.*;
import com.hrm.repository.*;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service quản lý nghiệp vụ Quyết định nhân sự (khen thưởng, kỷ luật, bồi thường/trợ cấp):
 * tạo mới, cập nhật, thu hồi, phê duyệt/từ chối, tra cứu danh sách và lịch sử biến động.
 * - {@code @Service}: Đánh dấu tầng xử lý nghiệp vụ được Spring quản lý.
 * - {@code @Transactional(readOnly = true)}: Mặc định các hàm truy vấn chạy ở chế độ chỉ đọc để tối ưu hiệu năng.
 */
@Service
@Transactional(readOnly = true)
public class EmployeeDecisionService {
    @org.springframework.beans.factory.annotation.Autowired private PersonnelScopeService personnelScope;
    private final EmployeeDecisionRepository decisions;
    private final EmployeeRepository employees;
    private final DecisionActorProvider actors;
    private final DecisionAuditService audit;
    private final PayrollHistoryGuard history;
    private final DecisionPayrollPolicy policy;
    private final Clock clock;
    private final DecisionNumberService numbers;

    /**
     * Khởi tạo service với các repository quyết định/nhân viên và các thành phần quy chế lương, cấp số, phân quyền, audit.
     */
    public EmployeeDecisionService(EmployeeDecisionRepository decisions, EmployeeRepository employees,
            DecisionActorProvider actors, DecisionAuditService audit, PayrollHistoryGuard history,
            DecisionPayrollPolicy policy, Clock clock, DecisionNumberService numbers) {
        this.decisions = decisions;
        this.employees = employees;
        this.actors = actors;
        this.audit = audit;
        this.history = history;
        this.policy = policy;
        this.clock = clock;
        this.numbers = numbers;
    }

    /**
     * Chức năng: Lấy thông tin chi tiết một quyết định nhân sự theo ID.
     * Đầu vào: {@code id} của quyết định cần xem.
     * Xử lý & Kết quả: Kiểm tra quyền quản lý qua {@code actors.requireManager()}, truy vấn bản ghi và trả về {@code DecisionResponse}.
     */
    public DecisionResponse get(Long id) {
        actors.requireManager();
        return dto(require(id));
    }

    /**
     * Chức năng: Lấy danh sách các hạng/mức khen thưởng đang áp dụng theo quy chế lương thưởng.
     * Xử lý & Kết quả: Kiểm tra quyền quản lý và trả về danh sách {@code RewardLevel} từ {@code DecisionPayrollPolicy}.
     */
    public java.util.List<DecisionPayrollPolicy.RewardLevel> rewardLevels() {
        actors.requireManager();
        return policy.rewards();
    }

    /**
     * Chức năng: Tra cứu danh sách quyết định nhân sự có phân trang và lọc theo nhân viên hoặc trạng thái duyệt.
     * Đầu vào: {@code employeeId} (tùy chọn), {@code status} (tùy chọn), {@code page} và {@code size}.
     * Xử lý & Kết quả: Kiểm tra tham số phân trang hợp lệ, tự động giới hạn phạm vi nhân viên nếu người gọi là HR
     * ({@code PersonnelScopeService.isHr()}), sắp xếp giảm dần theo ngày ban hành và trả về {@code PageResponse<DecisionResponse>}.
     */
    public PageResponse<DecisionResponse> list(Long employeeId, DecisionApprovalStatus status, int page, int size) {
        actors.requireManager();
        // Kiểm tra tham số phân trang và mã nhân viên hợp lệ trước khi truy vấn DB.
        if (page < 0 || size < 1 || size > 100 || employeeId != null && employeeId <= 0)
            throw error(HttpStatus.BAD_REQUEST, "page>=0; size 1..100; employeeId phải dương");
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "issuedDate", "decisionId"));
        var rows = PersonnelScopeService.isHr()
                ? decisions.searchScoped(employeeId, status, personnelScope.employees(), pageable)
                : decisions.search(employeeId, status, pageable);
        return new PageResponse<>(rows.getContent().stream().map(this::dto).toList(),
                rows.getNumber(), rows.getSize(), rows.getTotalElements(), rows.getTotalPages());
    }

    /**
     * Chức năng: Tạo mới một quyết định nhân sự ở trạng thái chờ duyệt ({@code CHO_DUYET}).
     * Đầu vào / Annotation: {@code @Transactional} mở giao dịch ghi dữ liệu; nhận {@code DecisionRequest}.
     * Xử lý & Kết quả: Khóa dòng nhân viên, kiểm tra quy tắc và tính số tiền qua {@code validateAndResolveAmount},
     * sinh số quyết định tự động qua {@code numbers.next}, lưu DB, ghi audit {@code DECISION_CREATE} và trả về {@code DecisionResponse}.
     */
    @Transactional
    public DecisionResponse create(DecisionRequest r) {
        var actor = actors.requireManager();
        var employee = lockEmployee(r.employeeId());
        BigDecimal amount = validateAndResolveAmount(r, null);
        String number=numbers.next(r.decisionType());
        // Đảm bảo số quyết định tự sinh chưa tồn tại để tránh trùng lặp mã chứng từ.
        if (decisions.existsByDecisionNumber(number))
            throw error(HttpStatus.CONFLICT, "Số quyết định đã tồn tại");
        var d = new EmployeeDecision();
        d.setEmployee(employee);
        copy(d, r, amount);
        d.setDecisionNumber(number);
        d.setIssuedBy(actor.accountId());
        d.setApprovalStatus(DecisionApprovalStatus.CHO_DUYET);
        d.setCreatedAt(LocalDateTime.now(clock));
        d.setCreatedBy(actor.accountId());
        decisions.saveAndFlush(d);
        var after = dto(d);
        audit.record(actor.accountId(), d.getDecisionId(), "DECISION_CREATE", auditReason(r), null, after);
        return after;
    }

    /**
     * Chức năng: Cập nhật nội dung một quyết định nhân sự khi vẫn đang ở trạng thái chờ duyệt.
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code id} quyết định và {@code DecisionRequest}.
     * Xử lý & Kết quả: Khóa nhân viên và quyết định, xác minh trạng thái {@code CHO_DUYET}, chặn đổi nhân viên/số quyết định/loại đã cấp số tự động,
     * tính lại số tiền, lưu cập nhật và ghi audit {@code DECISION_UPDATE}.
     */
    @Transactional
    public DecisionResponse update(Long id, DecisionRequest r) {
        var actor = actors.requireManager();
        var d = lock(id);
        pending(d);
        // Không cho phép đổi nhân viên hoặc số quyết định sau khi bản ghi đã được khởi tạo.
        if (!d.getEmployee().getEmployeeId().equals(r.employeeId())
                || r.decisionNumber()==null || !d.getDecisionNumber().equals(r.decisionNumber().trim()))
            throw error(HttpStatus.CONFLICT, "Không đổi nhân viên hoặc số quyết định sau khi tạo");
        // Nếu quyết định mang số tự động theo tiền tố (KT-/KL-/BT-), cấm đổi sang loại quyết định khác.
        if(d.getDecisionNumber().matches("(?:KT|KL|BT)-[0-9]+") && d.getDecisionType()!=r.decisionType())
            throw error(HttpStatus.CONFLICT,"Không đổi loại quyết định đã được cấp số tự động");
        BigDecimal amount = validateAndResolveAmount(r, d);
        var before = dto(d);
        copy(d, r, amount);
        touch(d, actor);
        decisions.saveAndFlush(d);
        var after = dto(d);
        audit.record(actor.accountId(), id, "DECISION_UPDATE", auditReason(r), before, after);
        return after;
    }

    /** Legacy DELETE endpoint now withdraws without removing history. */
    /**
     * Chức năng: Xử lý endpoint DELETE cũ bằng cách thu hồi quyết định thay vì xóa vật lý để bảo toàn lịch sử kiểm toán.
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code id} quyết định và {@code reason} (lý do).
     * Xử lý & Kết quả: Ủy quyền trực tiếp sang phương thức {@code withdraw(id, reason)}.
     */
    @Transactional
    public void delete(Long id, String reason) { withdraw(id,reason); }

    /**
     * Chức năng: Thu hồi quyết định đang chờ duyệt kèm lý do bắt buộc.
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code id} quyết định và {@code reason} (từ 1 đến 500 ký tự).
     * Xử lý & Kết quả: Khóa quyết định, kiểm tra trạng thái {@code CHO_DUYET} và lý do hợp lệ, chuyển trạng thái sang {@code DA_THU_HOI},
     * lưu DB, ghi audit {@code DECISION_WITHDRAW} và trả về {@code DecisionResponse}.
     */
    @Transactional
    public DecisionResponse withdraw(Long id,String reason){
        var actor=actors.requireManager();var d=lock(id);pending(d);
        // Bắt buộc nhập lý do thu hồi hợp lệ (1-500 ký tự) để phục vụ truy vết audit.
        if(reason==null||reason.isBlank()||reason.trim().length()>500)throw error(HttpStatus.BAD_REQUEST,"Nhập lý do thu hồi từ 1 đến 500 ký tự");
        var before=dto(d);d.setApprovalStatus(DecisionApprovalStatus.DA_THU_HOI);touch(d,actor);decisions.saveAndFlush(d);var after=dto(d);
        audit.record(actor.accountId(),id,"DECISION_WITHDRAW",reason.trim(),before,after);return after;
    }

    /**
     * Chức năng: Lấy lịch sử các thao tác (tạo, sửa, duyệt, từ chối, thu hồi) của một quyết định nhân sự.
     * Đầu vào: {@code id} của quyết định.
     * Xử lý & Kết quả: Gọi {@code get(id)} để kiểm tra quyền truy cập và tồn tại, sau đó lấy dữ liệu từ {@code audit.history(id)}.
     */
    public java.util.List<java.util.Map<String,Object>> decisionHistory(Long id){get(id);return audit.history(id);}

    /**
     * Chức năng: Phê duyệt một quyết định nhân sự đang chờ duyệt.
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code id} quyết định và {@code DecisionActionRequest} (lý do duyệt).
     * Xử lý & Kết quả: Gọi hàm dùng chung {@code review(id, r, true)} và trả về {@code DecisionResponse}.
     */
    @Transactional
    public DecisionResponse approve(Long id, DecisionActionRequest r) {
        return review(id, r, true);
    }

    /**
     * Chức năng: Từ chối một quyết định nhân sự đang chờ duyệt.
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code id} quyết định và {@code DecisionActionRequest} (lý do từ chối).
     * Xử lý & Kết quả: Gọi hàm dùng chung {@code review(id, r, false)} và trả về {@code DecisionResponse}.
     */
    @Transactional
    public DecisionResponse reject(Long id, DecisionActionRequest r) {
        return review(id, r, false);
    }

    /**
     * Chức năng: Xử lý chung luồng phê duyệt hoặc từ chối quyết định nhân sự.
     * Đầu vào: {@code id} quyết định, {@code r} chứa lý do thao tác và {@code approve} ({@code true} là duyệt, {@code false} là từ chối).
     * Xử lý & Kết quả: Khóa bản ghi, kiểm tra {@code CHO_DUYET} và quy tắc độc lập người duyệt ({@code reviewBlocker}),
     * kiểm tra kỳ lương chưa khóa nếu quyết định ảnh hưởng lương, cập nhật trạng thái {@code DA_DUYET}/{@code TU_CHOI} và ghi audit.
     */
    private DecisionResponse review(Long id, DecisionActionRequest r, boolean approve) {
        var actor = actors.requireManager();
        var d = lock(id);
        pending(d);
        String blocker=reviewBlocker(d,actor);
        // Chặn xử lý nếu người duyệt trùng người ban hành hoặc là nhân viên nhận quyết định.
        if(blocker!=null)throw error(HttpStatus.FORBIDDEN,blocker);
        DecisionRules.validate(d.getDecisionType(), d.getPayrollEffect(), d.getDisciplineForm(), d.getViolationDate(), d.getSalaryIncreaseDelayMonths());
        // Khi phê duyệt quyết định có cộng/trừ lương, phải kiểm tra quy chế đã xác nhận và kỳ lương tháng áp dụng chưa chốt.
        if (approve && d.getPayrollEffect() != DecisionPayrollEffect.NONE) {
            policy.requireConfirmed();
            history.assertMutable(d.getEmployee().getEmployeeId(), d.getApplyDate(), d.getApplyDate());
        }
        var before = dto(d);
        d.setApprovalStatus(approve ? DecisionApprovalStatus.DA_DUYET : DecisionApprovalStatus.TU_CHOI);
        d.setApprovedBy(actor.accountId());
        d.setApprovedAt(LocalDateTime.now(clock));
        touch(d, actor);
        decisions.saveAndFlush(d);
        var after = dto(d);
        audit.record(actor.accountId(), id, approve ? "DECISION_APPROVE" : "DECISION_REJECT", r.reason().trim(), before,
                after);
        return after;
    }

    /**
     * Chức năng: Tạo chuỗi lý do ghi vào audit log, tự động gắn thêm mã hạng thưởng nếu quyết định có chọn hạng thưởng.
     * Đầu vào: {@code DecisionRequest}.
     * Xử lý & Kết quả: Trả về chuỗi lý do đã chuẩn hóa.
     */
    private String auditReason(DecisionRequest r) {
        return r.rewardCode() == null ? r.reason().trim()
                : "Hạng thưởng " + r.rewardCode() + " — " + r.reason().trim();
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ của ngày ban hành, quy tắc nghiệp vụ và xác định số tiền áp dụng cho quyết định.
     * Đầu vào: {@code r} (dữ liệu yêu cầu) và {@code existing} (bản ghi cũ khi cập nhật, {@code null} khi tạo mới).
     * Xử lý & Kết quả: Kiểm tra qua {@code DecisionRules.validate}, tra cứu mức tiền từ {@code DecisionPayrollPolicy} nếu là khen thưởng cộng lương,
     * đối chiếu ràng buộc {@code amount} và {@code applyDate} theo {@code DecisionPayrollEffect}, trả về {@code BigDecimal} số tiền hợp lệ.
     */
    private BigDecimal validateAndResolveAmount(DecisionRequest r, EmployeeDecision existing) {
        DecisionRules.validate(r.decisionType(), r.payrollEffect(), r.disciplineForm(), r.violationDate(), r.salaryIncreaseDelayMonths());
        // Ngày ban hành quyết định không được vượt quá ngày hiện tại.
        if (r.issuedDate().isAfter(LocalDate.now(clock)))
            throw error(HttpStatus.BAD_REQUEST, "Ngày ban hành không được ở tương lai");
        boolean paidReward = r.decisionType() == DecisionType.KHEN_THUONG && r.payrollEffect() == DecisionPayrollEffect.ADD;
        if (!paidReward && r.rewardCode() != null)
            throw error(HttpStatus.BAD_REQUEST, "Hạng thưởng chỉ dùng cho quyết định khen thưởng cộng vào lương.");
        BigDecimal amount = r.amount();
        // Khen thưởng cộng vào lương không nhận số tiền nhập tay mà lấy theo quy chế thưởng của công ty.
        if (paidReward) {
            if (amount != null)
                throw error(HttpStatus.BAD_REQUEST, "Số tiền thưởng do hệ thống lấy theo quy chế.");
            if (r.rewardCode() == null && existing != null && existing.getDecisionType() == DecisionType.KHEN_THUONG
                    && existing.getPayrollEffect() == DecisionPayrollEffect.ADD) {
                amount = existing.getAmount();
            } else {
                amount = policy.rewardAmount(r.rewardCode());
            }
        }
        // Kiểm tra tính nhất quán giữa tác động lương (NONE/ADD/DEDUCT), số tiền và ngày áp dụng.
        if (r.payrollEffect() == DecisionPayrollEffect.NONE) {
            if (amount != null || r.applyDate() != null)
                throw error(HttpStatus.BAD_REQUEST, "NONE yêu cầu amount và applyDate là null");
        } else if (amount == null || amount.signum() <= 0 || r.applyDate() == null) {
            throw error(HttpStatus.BAD_REQUEST, "ADD/DEDUCT cần amount dương và applyDate");
        } else if (r.applyDate().isBefore(r.issuedDate())) {
            throw error(HttpStatus.BAD_REQUEST, "Ngày áp dụng không trước ngày ban hành");
        }
        return amount;
    }

    /**
     * Chức năng: Sao chép các trường thông tin nghiệp vụ từ {@code DecisionRequest} và số tiền đã tính vào entity {@code EmployeeDecision}.
     */
    private void copy(EmployeeDecision d, DecisionRequest r, BigDecimal amount) {

        d.setDecisionType(r.decisionType());
        d.setDisciplineForm(r.disciplineForm());
        d.setViolationDate(r.violationDate());
        d.setSalaryIncreaseDelayMonths(r.salaryIncreaseDelayMonths());
        d.setContent(r.content().trim());
        d.setIssuedDate(r.issuedDate());
        d.setPayrollEffect(r.payrollEffect());
        d.setAmount(amount);
        d.setApplyDate(r.applyDate());
    }

    /**
     * Chức năng: Cập nhật dấu thời gian và tài khoản sửa đổi cuối cùng cho quyết định.
     */
    private void touch(EmployeeDecision d, DecisionActor a) {
        d.setUpdatedAt(LocalDateTime.now(clock));
        d.setUpdatedBy(a.accountId());
    }

    /**
     * Chức năng: Tìm quyết định theo ID; ném ngoại lệ {@code NOT_FOUND} nếu không tồn tại.
     */
    private EmployeeDecision require(Long id) {
        return decisions.findById(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Không có quyết định"));
    }

    /**
     * Chức năng: Khóa dòng bản ghi nhân viên trong DB ({@code findByIdForUpdate}) để tránh xung đột khi thao tác đồng thời.
     */
    private Employee lockEmployee(Long id) {
        return employees.findByIdForUpdate(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Không có nhân viên"));
    }

    /**
     * Chức năng: Khóa bản ghi quyết định theo thứ tự chuẩn (khóa nhân viên trước, khóa quyết định sau) để phòng tránh deadlock.
     */
    private EmployeeDecision lock(Long id) {
        // Cùng thứ tự khóa với D10/D11: nhân viên trước rồi bản ghi nghiệp vụ.
        Long employeeId = decisions.findEmployeeIdById(id)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Không có quyết định"));
        lockEmployee(employeeId);
        return decisions.findByIdForUpdate(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Không có quyết định"));
    }

    /**
     * Chức năng: Kiểm tra quyết định phải đang ở trạng thái chờ duyệt ({@code CHO_DUYET}); ném lỗi {@code CONFLICT} nếu đã xử lý.
     */
    private void pending(EmployeeDecision d) {
        if (d.getApprovalStatus() != DecisionApprovalStatus.CHO_DUYET)
            throw error(HttpStatus.CONFLICT, "Chỉ sửa/xóa/xử lý quyết định đang CHO_DUYET");
    }

    /**
     * Chức năng: Xác định lý do chặn quyền phê duyệt/từ chối nhằm đảm bảo nguyên tắc kiểm soát chéo (tách bạch người lập và người duyệt).
     * Đầu vào: {@code d} (quyết định) và {@code actor} (người dùng hiện tại).
     * Xử lý & Kết quả: Trả về thông báo chặn nếu đã xử lý, trùng người ban hành, hoặc áp dụng cho chính mình; trả về {@code null} nếu hợp lệ.
     */
    private String reviewBlocker(EmployeeDecision d,DecisionActor actor){
        if(d.getApprovalStatus()!=DecisionApprovalStatus.CHO_DUYET)return "Quyết định đã xử lý";
        if(Objects.equals(actor.accountId(),d.getIssuedBy()))return "Bạn là người ban hành quyết định này. Cần tài khoản ADMIN/HR khác có thẩm quyền duyệt hoặc từ chối.";
        if(Objects.equals(actor.employeeId(),d.getEmployee().getEmployeeId()))return "Quyết định áp dụng cho chính bạn. Cần người xử lý độc lập.";
        return null;
    }
    /**
     * Chức năng: Chuyển đổi entity {@code EmployeeDecision} sang DTO {@code DecisionResponse} kèm thông tin {@code reviewBlocker} cho giao diện.
     */
    private DecisionResponse dto(EmployeeDecision d) {
        return new DecisionResponse(d.getDecisionId(), d.getEmployee().getEmployeeId(), d.getDecisionNumber(),
                d.getDecisionType(), d.getContent(), d.getIssuedDate(), d.getIssuedBy(), d.getApprovalStatus(),
                d.getApprovedBy(), d.getApprovedAt(), d.getPayrollEffect(), d.getAmount(), d.getApplyDate(),
                d.getDisciplineForm(), d.getViolationDate(), d.getSalaryIncreaseDelayMonths(),reviewBlocker(d,actors.requireManager()));
    }

    /**
     * Chức năng: Tạo nhanh ngoại lệ nghiệp vụ {@code BusinessException} với HTTP status và thông báo lỗi.
     */
    private BusinessException error(HttpStatus s, String m) {
        return new BusinessException(s, m);
    }
}
