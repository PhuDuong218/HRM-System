
package com.hrm.model;

import java.time.LocalDate;

import com.hrm.enums.ContractStatus;
import com.hrm.enums.TerminationReasonType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Thực thể ánh xạ bảng hợp đồng lao động ({@code dbo.contracts}) trong hệ thống HRM.
 * Lưu thông tin hợp đồng của từng nhân viên, thời hạn, trạng thái hiệu lực và lý do chấm dứt (nếu có);
 * kế thừa {@link BaseEntity} để quản lý thông tin audit và phiên bản dữ liệu.
 */
@Entity
@Table(name = "contracts", schema = "dbo")
public class Contract extends BaseEntity {

    // Khóa chính tự tăng (IDENTITY) định danh hợp đồng
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "contract_id")
    private Long contractId;

    // Liên kết nhiều-một (Lazy) tới nhân viên sở hữu hợp đồng; bắt buộc có employee_id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    // Liên kết nhiều-một (Lazy) tới danh mục loại hợp đồng áp dụng; bắt buộc có contract_type_id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contract_type_id", nullable = false)
    private ContractType contractType;

    // Số hiệu hợp đồng duy nhất trong hệ thống
    @Column(name = "contract_number", nullable = false, length = 50, unique = true)
    private String contractNumber;

    // Ngày ký kết hợp đồng
    @Column(name = "signed_date", nullable = false)
    private LocalDate signedDate;

    // Ngày hợp đồng bắt đầu có hiệu lực
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    // Ngày hết hạn hợp đồng (null đối với hợp đồng không xác định thời hạn)
    @Column(name = "end_date")
    private LocalDate endDate;

    // Trạng thái hiện tại của hợp đồng (ContractStatus), lưu xuống DB dạng chuỗi (EnumType.STRING)
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ContractStatus status;

    // Phân loại lý do chấm dứt hợp đồng (nếu hợp đồng đã kết thúc), lưu dạng chuỗi
    @Enumerated(EnumType.STRING)
    @Column(name = "termination_reason_type", length = 30)
    private TerminationReasonType terminationReasonType;

    public TerminationReasonType getTerminationReasonType() {
        return terminationReasonType;
    }

    public void setTerminationReasonType(TerminationReasonType value) {
        terminationReasonType = value;
    }

    // Nhóm thử việc áp dụng cho hợp đồng thử việc (ProbationGroup), lưu dạng chuỗi
    @Enumerated(EnumType.STRING)
    @Column(name="probation_group", length=30)
    private com.hrm.enums.ProbationGroup probationGroup;
    public com.hrm.enums.ProbationGroup getProbationGroup(){return probationGroup;}
    public void setProbationGroup(com.hrm.enums.ProbationGroup value){probationGroup=value;}
    public Contract() {
    }

    public Long getContractId() {
        return contractId;
    }

    public Employee getEmployee() {
        return employee;
    }

    public void setEmployee(Employee value) {
        employee = value;
    }

    public ContractType getContractType() {
        return contractType;
    }

    public void setContractType(ContractType value) {
        contractType = value;
    }

    public String getContractNumber() {
        return contractNumber;
    }

    public void setContractNumber(String value) {
        contractNumber = value;
    }

    public LocalDate getSignedDate() {
        return signedDate;
    }

    public void setSignedDate(LocalDate value) {
        signedDate = value;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate value) {
        startDate = value;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate value) {
        endDate = value;
    }

    public ContractStatus getStatus() {
        return status;
    }

    public void setStatus(ContractStatus value) {
        status = value;
    }
}
