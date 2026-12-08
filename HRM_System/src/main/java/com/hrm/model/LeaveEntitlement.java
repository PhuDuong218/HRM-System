package com.hrm.model;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Entity ánh xạ bảng {@code leave_entitlements}, lưu trữ hạn mức giờ nghỉ phép được cấp của từng nhân viên theo kỳ.
 * Kế thừa {@link BaseEntity} để tự động theo dõi thông tin tạo/cập nhật; {@code @Entity} và {@code @Table} ánh xạ JPA xuống CSDL.
 */
@Entity
@Table(name = "leave_entitlements")
public class LeaveEntitlement extends BaseEntity {

    /** Khóa chính định danh bản ghi hạn mức nghỉ phép, tự tăng theo chiến lược {@code IDENTITY}. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "entitlement_id")
    private Long entitlementId;

    /** Nhân viên được cấp hạn mức phép; dùng {@code FetchType.LAZY} để chỉ tải thông tin nhân viên khi cần và bắt buộc qua {@code @JoinColumn}. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    /** Loại nghỉ phép áp dụng (phép năm, nghỉ ốm...); liên kết nhiều-một tải lười tới bảng {@code leave_types}. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "leave_type_id", nullable = false)
    private LeaveType leaveType;

    /** Ngày bắt đầu kỳ hiệu lực của hạn mức nghỉ phép (bắt buộc). */
    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    /** Ngày kết thúc kỳ hiệu lực của hạn mức nghỉ phép (bắt buộc). */
    @Column(name = "period_end", nullable = false)
    private LocalDate periodEnd;

    /** Tổng số giờ phép được hưởng trong kỳ (lưu chính xác tới 4 chữ số thập phân để quy đổi theo giờ/ngày). */
    @Column(name = "entitled_hours",
            nullable = false,
            precision = 9,
            scale = 4)
    private BigDecimal entitledHours;

    public Long getEntitlementId() {
        return entitlementId;
    }

    public void setEntitlementId(Long entitlementId) {
        this.entitlementId = entitlementId;
    }

    public Employee getEmployee() {
        return employee;
    }

    public void setEmployee(Employee employee) {
        this.employee = employee;
    }

    public LeaveType getLeaveType() {
        return leaveType;
    }

    public void setLeaveType(LeaveType leaveType) {
        this.leaveType = leaveType;
    }

    public LocalDate getPeriodStart() {
        return periodStart;
    }

    public void setPeriodStart(LocalDate periodStart) {
        this.periodStart = periodStart;
    }

    public LocalDate getPeriodEnd() {
        return periodEnd;
    }

    public void setPeriodEnd(LocalDate periodEnd) {
        this.periodEnd = periodEnd;
    }

    public BigDecimal getEntitledHours() {
        return entitledHours;
    }

    public void setEntitledHours(BigDecimal entitledHours) {
        this.entitledHours = entitledHours;
    }
}
