package com.hrm.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.hrm.enums.AllowanceCalculationBasis;
import com.hrm.enums.AllowanceAmountType;
import jakarta.persistence.*;

/**
 * Entity lưu thông tin phụ cấp áp dụng cho từng nhân viên theo giai đoạn hiệu lực (kế thừa BaseEntity).
 * Annotation @Entity đánh dấu thực thể JPA và @Table(name="employee_allowances",schema="dbo") ánh xạ tới bảng dbo.employee_allowances.
 */
@Entity
@Table(name="employee_allowances",schema="dbo")
public class EmployeeAllowance extends BaseEntity {
    // Khóa chính tự tăng (@Id, GenerationType.IDENTITY) của bản ghi phụ cấp nhân viên.
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    @Column(name="employee_allowance_id") private Long employeeAllowanceId;
    // Nhân viên được hưởng phụ cấp (@ManyToOne LAZY tránh tải thừa dữ liệu; @JoinColumn employee_id bắt buộc).
    @ManyToOne(fetch=FetchType.LAZY,optional=false)
    @JoinColumn(name="employee_id",nullable=false) private Employee employee;
    // Loại phụ cấp áp dụng (@ManyToOne LAZY; @JoinColumn allowance_type_id bắt buộc).
    @ManyToOne(fetch=FetchType.LAZY,optional=false)
    @JoinColumn(name="allowance_type_id",nullable=false) private AllowanceType allowanceType;
    // Ngày bắt đầu áp dụng phụ cấp (bắt buộc).
    @Column(name="effective_from",nullable=false) private LocalDate effectiveFrom;
    // Ngày kết thúc áp dụng phụ cấp (null nếu vẫn còn hiệu lực).
    @Column(name="effective_to") private LocalDate effectiveTo;
    // Căn cứ tính phụ cấp (THEO_KY, THEO_NGAY_CONG, THEO_GIO); @Enumerated(EnumType.STRING) lưu tên enum dạng chuỗi.
    @Enumerated(EnumType.STRING)
    @Column(name="calculation_basis",nullable=false,length=20) private AllowanceCalculationBasis calculationBasis;
    // Mức phụ cấp (số tiền cố định hoặc % tùy theo amountType).
    @Column(name="amount",nullable=false,precision=19,scale=4) private BigDecimal amount;
    // Kiểu giá trị phụ cấp (FIXED hoặc PERCENT_BASE_SALARY), mặc định FIXED; lưu chuỗi bằng @Enumerated(EnumType.STRING).
    @Enumerated(EnumType.STRING)
    @Column(name="amount_type",nullable=false,length=24) private AllowanceAmountType amountType = AllowanceAmountType.FIXED;
    // Ghi chú điều kiện hưởng phụ cấp (nếu có).
    @Column(name="condition_note",length=1000) private String conditionNote;

    public EmployeeAllowance() {}
    public Long getEmployeeAllowanceId() { return employeeAllowanceId; }
    public Employee getEmployee() { return employee; }
    public void setEmployee(Employee v) { employee=v; }
    public AllowanceType getAllowanceType() { return allowanceType; }
    public void setAllowanceType(AllowanceType v) { allowanceType=v; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(LocalDate v) { effectiveFrom=v; }
    public LocalDate getEffectiveTo() { return effectiveTo; }
    public void setEffectiveTo(LocalDate v) { effectiveTo=v; }
    public AllowanceCalculationBasis getCalculationBasis() { return calculationBasis; }
    public void setCalculationBasis(AllowanceCalculationBasis v) { calculationBasis=v; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal v) { amount=v; }
    public AllowanceAmountType getAmountType() { return amountType; }
    public void setAmountType(AllowanceAmountType v) { amountType=v; }
    public String getConditionNote() { return conditionNote; }
    public void setConditionNote(String v) { conditionNote=v; }
}
