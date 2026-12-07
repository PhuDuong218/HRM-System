package com.hrm.model;

import jakarta.persistence.*;

/**
 * Thực thể ánh xạ bảng danh mục loại hợp đồng ({@code dbo.contract_types}) trong hệ thống HRM.
 * Định nghĩa các loại hợp đồng (thử việc, xác định thời hạn, không xác định thời hạn...) và giới hạn thời gian;
 * kế thừa {@link BaseEntity} để lưu vết audit và kiểm soát phiên bản.
 */
@Entity
@Table(name = "contract_types", schema = "dbo")
public class ContractType extends BaseEntity {
    // Khóa chính tự tăng (IDENTITY) định danh loại hợp đồng
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "contract_type_id")
    private Long contractTypeId;

    // Mã loại hợp đồng duy nhất trong hệ thống (không trùng lặp)
    @Column(name = "type_code", nullable = false, length = 50, unique = true)
    private String typeCode;

    // Tên hiển thị của loại hợp đồng
    @Column(name = "type_name", nullable = false, length = 200)
    private String typeName;

    // Trạng thái kích hoạt cho biết loại hợp đồng có còn được sử dụng hay không
    @Column(name = "is_active", nullable = false)
    private Boolean isActive;

    // Phân loại tính chất thời hạn hợp đồng (ContractTermKind), lưu dạng chuỗi (EnumType.STRING)
    @Enumerated(EnumType.STRING)
    @Column(name="term_kind", nullable=false, length=20)
    private com.hrm.enums.ContractTermKind termKind;
    // Thời hạn tối đa tính theo tháng cho loại hợp đồng có thời hạn hoặc thử việc
    @Column(name="max_months") private Integer maxMonths;
    public com.hrm.enums.ContractTermKind getTermKind(){return termKind;}
    public void setTermKind(com.hrm.enums.ContractTermKind value){termKind=value;}
    public Integer getMaxMonths(){return maxMonths;}
    public void setMaxMonths(Integer value){maxMonths=value;}
    public ContractType() {}
    public Long getContractTypeId() { return contractTypeId; }
    public String getTypeCode() { return typeCode; }
    public void setTypeCode(String value) { typeCode = value; }
    public String getTypeName() { return typeName; }
    public void setTypeName(String value) { typeName = value; }
    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean value) { isActive = value; }
}