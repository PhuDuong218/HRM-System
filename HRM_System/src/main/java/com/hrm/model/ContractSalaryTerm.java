package com.hrm.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.hrm.enums.PayBasis;
import jakarta.persistence.*;

/**
 * Thực thể ánh xạ bảng điều khoản lương theo hợp đồng ({@code dbo.contract_salary_terms}).
 * Lưu các giai đoạn áp dụng mức lương cơ bản, cơ sở tính lương và mức lương tham chiếu chính thức của hợp đồng;
 * kế thừa {@link BaseEntity} để lưu thông tin audit và phiên bản dữ liệu.
 */
@Entity
@Table(name="contract_salary_terms", schema="dbo")
public class ContractSalaryTerm extends BaseEntity {
    // Khóa chính tự tăng (IDENTITY) định danh điều khoản lương
    @Id
    @GeneratedValue(strategy=GenerationType.IDENTITY)
    @Column(name="salary_term_id")
    private Long salaryTermId;

    // Liên kết nhiều-một (Lazy) tới hợp đồng chứa điều khoản lương này; bắt buộc có contract_id
    @ManyToOne(fetch=FetchType.LAZY, optional=false)
    @JoinColumn(name="contract_id", nullable=false)
    private Contract contract;

    // Ngày điều khoản lương bắt đầu có hiệu lực
    @Column(name="effective_from", nullable=false)
    private LocalDate effectiveFrom;
    // Ngày hết hiệu lực của điều khoản lương (null nếu đang áp dụng)
    @Column(name="effective_to")
    private LocalDate effectiveTo;
    // Mức lương cơ bản thỏa thuận (precision=19, scale=4 đảm bảo độ chính xác tiền tệ)
    @Column(name="base_salary", nullable=false, precision=19, scale=4)
    private BigDecimal baseSalary;
    // Cơ sở trả lương (PayBasis: theo tháng/ngày/giờ...), lưu dạng chuỗi (EnumType.STRING)
    @Enumerated(EnumType.STRING)
    @Column(name="pay_basis", nullable=false, length=10)
    private PayBasis payBasis;
    // Số hiệu/tham chiếu văn bản hoặc phụ lục điều chỉnh lương
    @Column(name="document_reference", length=500)
    private String documentReference;

    // Mức lương chính thức tham chiếu (thường dùng cho hợp đồng thử việc để ghi nhận mức lương sau thử việc)
    @Column(name="official_reference_salary",precision=19,scale=4)
    private BigDecimal officialReferenceSalary;
    // Cơ sở trả lương của mức lương tham chiếu chính thức, lưu dạng chuỗi (EnumType.STRING)
    @Enumerated(EnumType.STRING)
    @Column(name="official_reference_pay_basis",length=10)
    private PayBasis officialReferencePayBasis;
    public BigDecimal getOfficialReferenceSalary(){return officialReferenceSalary;}
    public void setOfficialReferenceSalary(BigDecimal value){officialReferenceSalary=value;}
    public PayBasis getOfficialReferencePayBasis(){return officialReferencePayBasis;}
    public void setOfficialReferencePayBasis(PayBasis value){officialReferencePayBasis=value;}
    public ContractSalaryTerm() {}
    public Long getSalaryTermId() { return salaryTermId; }
    public Contract getContract() { return contract; }
    public void setContract(Contract value) { contract=value; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(LocalDate value) { effectiveFrom=value; }
    public LocalDate getEffectiveTo() { return effectiveTo; }
    public void setEffectiveTo(LocalDate value) { effectiveTo=value; }
    public BigDecimal getBaseSalary() { return baseSalary; }
    public void setBaseSalary(BigDecimal value) { baseSalary=value; }
    public PayBasis getPayBasis() { return payBasis; }
    public void setPayBasis(PayBasis value) { payBasis=value; }
    public String getDocumentReference() { return documentReference; }
    public void setDocumentReference(String value) { documentReference=value; }
}