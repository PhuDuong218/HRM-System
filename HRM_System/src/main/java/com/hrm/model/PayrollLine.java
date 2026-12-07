package com.hrm.model;

import jakarta.persistence.*;
import java.math.BigDecimal;

/**
 * Entity ánh xạ bảng {@code payroll_lines}, lưu từng dòng khoản mục thu nhập hoặc khấu trừ chi tiết trên bảng lương nhân viên.
 * Lưu snapshot mã/tên/chiều của thành phần lương tại thời điểm tính để đảm bảo lịch sử lương không bị sai lệch khi danh mục gốc thay đổi.
 */
@Entity
@Table(name = "payroll_lines")
public class PayrollLine extends BaseEntity {

    /** Khóa chính định danh dòng chi tiết khoản lương, tự tăng theo chiến lược {@code IDENTITY}. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "payroll_line_id")
    private Long payrollLineId;

    /** ID bản ghi tổng hợp chi tiết lương nhân viên ({@code payroll_details}) mà dòng này thuộc về (bắt buộc). */
    @Column(name = "payroll_detail_id", nullable = false)
    private Long payrollDetailId;

    /** ID thành phần lương gốc trong danh mục cấu hình (bắt buộc). */
    @Column(name = "component_id", nullable = false)
    private Long componentId;

    /** Số thứ tự hiển thị của dòng khoản mục trên bảng lương/phiếu lương (bắt buộc). */
    @Column(name = "line_no", nullable = false)
    private Integer lineNo;

    /** Bản sao mã thành phần lương tại thời điểm tính lương (tránh thay đổi lịch sử khi sửa danh mục). */
    @Column(name = "component_code_snapshot", nullable = false, length = 50)
    private String componentCodeSnapshot;

    /** Bản sao tên thành phần lương tại thời điểm tính lương. */
    @Column(name = "component_name_snapshot", nullable = false, length = 200)
    private String componentNameSnapshot;

    /** Chiều tác động của khoản mục tại thời điểm tính ({@code ADD}: cộng thu nhập hoặc {@code DEDUCT}: khấu trừ). */
    @Column(name = "direction_snapshot", nullable = false, length = 10)
    private String directionSnapshot; // ADD hoặc DEDUCT

    /** Số lượng đơn vị tính (ngày công, giờ tăng ca...) làm căn cứ nhân ra thành tiền. */
    @Column(name = "quantity", precision = 9, scale = 4)
    private BigDecimal quantity;

    /** Đơn giá cho mỗi đơn vị tính (ví dụ: lương ngày, đơn giá giờ công). */
    @Column(name = "unit_rate", precision = 19, scale = 4)
    private BigDecimal unitRate;

    /** Hệ số nhân áp dụng cho khoản mục (ví dụ: hệ số OT 1.5, 2.0...). */
    @Column(name = "multiplier", precision = 9, scale = 4)
    private BigDecimal multiplier;

    /** Thành tiền cuối cùng của dòng khoản mục (bắt buộc, lưu 4 chữ số thập phân). */
    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    /** Diễn giải công thức hoặc ghi chú giải thích cách tính khoản mục này cho nhân viên đối soát. */
    @Column(name = "explanation", length = 2000)
    private String explanation;

    /** Constructor mặc định phục vụ JPA khởi tạo entity. */
    public PayrollLine() {}

    // Getters & Setters
    public Long getPayrollLineId() { return payrollLineId; }
    public void setPayrollLineId(Long payrollLineId) { this.payrollLineId = payrollLineId; }

    public Long getPayrollDetailId() { return payrollDetailId; }
    public void setPayrollDetailId(Long payrollDetailId) { this.payrollDetailId = payrollDetailId; }

    public Long getComponentId() { return componentId; }
    public void setComponentId(Long componentId) { this.componentId = componentId; }

    public Integer getLineNo() { return lineNo; }
    public void setLineNo(Integer lineNo) { this.lineNo = lineNo; }

    public String getComponentCodeSnapshot() { return componentCodeSnapshot; }
    public void setComponentCodeSnapshot(String componentCodeSnapshot) { this.componentCodeSnapshot = componentCodeSnapshot; }

    public String getComponentNameSnapshot() { return componentNameSnapshot; }
    public void setComponentNameSnapshot(String componentNameSnapshot) { this.componentNameSnapshot = componentNameSnapshot; }

    public String getDirectionSnapshot() { return directionSnapshot; }
    public void setDirectionSnapshot(String directionSnapshot) { this.directionSnapshot = directionSnapshot; }

    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }

    public BigDecimal getUnitRate() { return unitRate; }
    public void setUnitRate(BigDecimal unitRate) { this.unitRate = unitRate; }

    public BigDecimal getMultiplier() { return multiplier; }
    public void setMultiplier(BigDecimal multiplier) { this.multiplier = multiplier; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public String getExplanation() { return explanation; }
    public void setExplanation(String explanation) { this.explanation = explanation; }
}