package com.hrm.model;

import java.math.BigDecimal;
import java.time.*;
import com.hrm.enums.*;
import jakarta.persistence.*;

/**
 * Entity quản lý các quyết định nhân sự (khen thưởng, kỷ luật, bồi thường) gắn với nhân viên (kế thừa BaseEntity).
 * Annotation @Entity đánh dấu thực thể JPA và @Table(name = "employee_decisions", schema = "dbo") ánh xạ tới bảng dbo.employee_decisions.
 */
@Entity
@Table(name = "employee_decisions", schema = "dbo")
public class EmployeeDecision extends BaseEntity {
    // Khóa chính tự tăng (@Id, GenerationType.IDENTITY) của quyết định nhân sự.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "decision_id")
    private Long decisionId;
    // Nhân viên liên quan đến quyết định (@ManyToOne LAZY; @JoinColumn employee_id bắt buộc).
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;
    // Số hiệu quyết định duy nhất (unique = true, bắt buộc) dùng để tra cứu văn bản.
    @Column(name = "decision_number", nullable = false, unique = true, length = 50)
    private String decisionNumber;
    // Loại quyết định (KHEN_THUONG, KY_LUAT, BOI_THUONG); @Enumerated(EnumType.STRING) lưu tên enum dạng chuỗi.
    @Enumerated(EnumType.STRING)
    @Column(name = "decision_type", nullable = false, length = 20)
    private DecisionType decisionType;
    // Nội dung chi tiết của quyết định (bắt buộc, tối đa 2000 ký tự).
    @Column(name = "content", nullable = false, length = 2000)
    private String content;
    // Ngày ban hành quyết định (bắt buộc).
    @Column(name = "issued_date", nullable = false)
    private LocalDate issuedDate;
    // ID người lập/ban hành quyết định (bắt buộc).
    @Column(name = "issued_by", nullable = false)
    private Long issuedBy;
    // ID người phê duyệt quyết định (null nếu chưa duyệt).
    @Column(name = "approved_by")
    private Long approvedBy;
    // Thời điểm phê duyệt quyết định (kiểu datetime2(3) trong SQL Server).
    @Column(name = "approved_at", columnDefinition = "datetime2(3)")
    private LocalDateTime approvedAt;
    // Trạng thái phê duyệt (CHO_DUYET, DA_DUYET, TU_CHOI, DA_THU_HOI); @Enumerated(EnumType.STRING) lưu tên enum dạng chuỗi.
    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 20)
    private DecisionApprovalStatus approvalStatus;
    // Mức độ ảnh hưởng vào bảng lương (NONE, ADD cộng thưởng, DEDUCT khấu trừ); lưu chuỗi với @Enumerated(EnumType.STRING).
    @Enumerated(EnumType.STRING)
    @Column(name = "payroll_effect", nullable = false, length = 10)
    private DecisionPayrollEffect payrollEffect;
    // Số tiền thưởng, bồi thường hoặc khấu trừ lương (nếu có).
    @Column(name = "amount", precision = 19, scale = 4)
    private BigDecimal amount;
    // Ngày áp dụng hiệu lực quyết định vào kỳ tính lương.
    @Column(name = "apply_date")
    private LocalDate applyDate;

    // Hình thức kỷ luật (KHIEN_TRACH, KEO_DAI_NANG_LUONG, CACH_CHUC, SA_THAI) nếu là quyết định kỷ luật.
    @Enumerated(EnumType.STRING)
    @Column(name = "discipline_form", length = 30)
    private DisciplineForm disciplineForm;
    // Ngày xảy ra hành vi vi phạm (áp dụng với quyết định kỷ luật).
    @Column(name = "violation_date")
    private LocalDate violationDate;
    // Số tháng kéo dài thời hạn nâng lương (dùng khi hình thức kỷ luật là KEO_DAI_NANG_LUONG).
    @Column(name = "salary_increase_delay_months")
    private Integer salaryIncreaseDelayMonths;

    public DisciplineForm getDisciplineForm() { return disciplineForm; }
    public void setDisciplineForm(DisciplineForm value) { disciplineForm = value; }
    public LocalDate getViolationDate() { return violationDate; }
    public void setViolationDate(LocalDate value) { violationDate = value; }
    public Integer getSalaryIncreaseDelayMonths() { return salaryIncreaseDelayMonths; }
    public void setSalaryIncreaseDelayMonths(Integer value) { salaryIncreaseDelayMonths = value; }

    public EmployeeDecision() {
    }

    public Long getDecisionId() {
        return decisionId;
    }

    public Employee getEmployee() {
        return employee;
    }

    public void setEmployee(Employee v) {
        employee = v;
    }

    public String getDecisionNumber() {
        return decisionNumber;
    }

    public void setDecisionNumber(String v) {
        decisionNumber = v;
    }

    public DecisionType getDecisionType() {
        return decisionType;
    }

    public void setDecisionType(DecisionType v) {
        decisionType = v;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String v) {
        content = v;
    }

    public LocalDate getIssuedDate() {
        return issuedDate;
    }

    public void setIssuedDate(LocalDate v) {
        issuedDate = v;
    }

    public Long getIssuedBy() {
        return issuedBy;
    }

    public void setIssuedBy(Long v) {
        issuedBy = v;
    }

    public Long getApprovedBy() {
        return approvedBy;
    }

    public void setApprovedBy(Long v) {
        approvedBy = v;
    }

    public LocalDateTime getApprovedAt() {
        return approvedAt;
    }

    public void setApprovedAt(LocalDateTime v) {
        approvedAt = v;
    }

    public DecisionApprovalStatus getApprovalStatus() {
        return approvalStatus;
    }

    public void setApprovalStatus(DecisionApprovalStatus v) {
        approvalStatus = v;
    }

    public DecisionPayrollEffect getPayrollEffect() {
        return payrollEffect;
    }

    public void setPayrollEffect(DecisionPayrollEffect v) {
        payrollEffect = v;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal v) {
        amount = v;
    }

    public LocalDate getApplyDate() {
        return applyDate;
    }

    public void setApplyDate(LocalDate v) {
        applyDate = v;
    }
}
