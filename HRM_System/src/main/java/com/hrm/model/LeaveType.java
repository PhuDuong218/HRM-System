package com.hrm.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Entity ánh xạ bảng {@code leave_types}, quản lý danh mục các loại nghỉ phép trong hệ thống (phép năm, nghỉ ốm, nghỉ không lương...).
 * Kế thừa {@link BaseEntity}; {@code @Entity} và {@code @Table} cấu hình ánh xạ đối tượng với bảng danh mục trong CSDL.
 */
@Entity
@Table(name = "leave_types")
public class LeaveType extends BaseEntity {

    /** Khóa chính định danh loại nghỉ phép, tự tăng theo chiến lược {@code IDENTITY}. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "leave_type_id")
    private Long leaveTypeId;

    /** Mã nghiệp vụ duy nhất của loại nghỉ phép (tối đa 50 ký tự, bắt buộc). */
    @Column(name = "type_code", nullable = false, length = 50)
    private String typeCode;

    /** Tên hiển thị của loại nghỉ phép (tối đa 200 ký tự, bắt buộc). */
    @Column(name = "type_name", nullable = false, length = 200)
    private String typeName;

    /** Cờ xác định loại nghỉ phép này có được hưởng lương khi tính công/lương hay không (mặc định {@code false}). */
    @Column(name = "is_paid", nullable = false)
    private Boolean isPaid = false; 

    /** Trạng thái kích hoạt loại nghỉ phép để cho phép sử dụng khi tạo đơn mới (mặc định {@code true}). */
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    public Long getLeaveTypeId() {
        return leaveTypeId;
    }

    public void setLeaveTypeId(Long leaveTypeId) {
        this.leaveTypeId = leaveTypeId;
    }

    public String getTypeCode() {
        return typeCode;
    }

    public void setTypeCode(String typeCode) {
        this.typeCode = typeCode;
    }

    public String getTypeName() {
        return typeName;
    }

    public void setTypeName(String typeName) {
        this.typeName = typeName;
    }

    public Boolean getIsPaid() {
        return isPaid;
    }

    public void setIsPaid(Boolean isPaid) {
        this.isPaid = isPaid;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }
}