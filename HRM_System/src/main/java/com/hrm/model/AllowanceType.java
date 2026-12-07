package com.hrm.model;

import jakarta.persistence.*;

/**
 * Thực thể ánh xạ bảng danh mục loại phụ cấp ({@code dbo.allowance_types}) trong hệ thống HRM.
 * Kế thừa {@link BaseEntity} để lưu vết thời gian, người tạo/cập nhật và kiểm soát phiên bản dữ liệu.
 * Sử dụng {@code @Entity} và {@code @Table} để khai báo ánh xạ ORM với JPA/Hibernate.
 */
@Entity
@Table(name="allowance_types", schema="dbo")
public class AllowanceType extends BaseEntity {
    // Khóa chính tự tăng (IDENTITY) định danh loại phụ cấp
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    @Column(name="allowance_type_id")
    private Long allowanceTypeId;
    // Mã loại phụ cấp duy nhất (không trùng lặp, tối đa 50 ký tự)
    @Column(name="type_code", nullable=false, unique=true, length=50)
    private String typeCode;
    // Tên hiển thị của loại phụ cấp (ví dụ: phụ cấp ăn trưa, xăng xe, trách nhiệm)
    @Column(name="type_name", nullable=false, length=200)
    private String typeName;
    // Mô tả chi tiết chính sách áp dụng của loại phụ cấp
    @Column(name="description", length=1000)
    private String description;
    // Trạng thái kích hoạt cho biết loại phụ cấp còn được sử dụng hay không
    @Column(name="is_active", nullable=false)
    private Boolean isActive;
    // Đánh dấu khoản phụ cấp có chịu thuế thu nhập cá nhân (TNCN) hay không (mặc định có)
    @Column(name="is_taxable", nullable=false)
    private boolean taxable = true;
    // Đánh dấu khoản phụ cấp có được tính vào mức đóng bảo hiểm xã hội (BHXH) hay không
    @Column(name="counts_for_social_insurance", nullable=false)
    private boolean countsForSocialInsurance;

    public AllowanceType() {}
    public Long getAllowanceTypeId() { return allowanceTypeId; }
    public String getTypeCode() { return typeCode; }
    public void setTypeCode(String v) { typeCode=v; }
    public String getTypeName() { return typeName; }
    public void setTypeName(String v) { typeName=v; }
    public String getDescription() { return description; }
    public void setDescription(String v) { description=v; }
    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean v) { isActive=v; }
    public boolean isTaxable() { return taxable; }
    public void setTaxable(boolean taxable) { this.taxable = taxable; }
    public boolean isCountsForSocialInsurance() { return countsForSocialInsurance; }
    public void setCountsForSocialInsurance(boolean value) { countsForSocialInsurance = value; }
}
