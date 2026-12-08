package com.hrm.repository.projection;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Interface Projection ánh xạ từng dòng chi tiết thu nhập/khấu trừ trong bảng lương của một nhân viên.
 * Dùng khi hiển thị chi tiết phiếu lương (lương cơ bản, phụ cấp, OT, thưởng, bảo hiểm, thuế...).
 */
public interface EmployeePayrollLineView {

    /**
     * Chức năng: Lấy ID bản ghi chi tiết lương của nhân viên trong kỳ lương.
     * Kết quả: ID chi tiết bảng lương ({@link Long}).
     */
    Long getPayrollDetailId();

    /**
     * Chức năng: Lấy mã kỳ lương (ví dụ: 2026-03).
     * Kết quả: Chuỗi mã kỳ lương.
     */
    String getPeriodCode();

    /**
     * Chức năng: Lấy ngày bắt đầu của kỳ lương.
     * Kết quả: Ngày bắt đầu ({@link LocalDate}).
     */
    LocalDate getPeriodStart();

    /**
     * Chức năng: Lấy ngày kết thúc của kỳ lương.
     * Kết quả: Ngày kết thúc ({@link LocalDate}).
     */
    LocalDate getPeriodEnd();

    /**
     * Chức năng: Lấy mã thành phần lương của dòng tính lương.
     * Kết quả: Mã thành phần lương.
     */
    String getComponentCode();

    /**
     * Chức năng: Lấy tên hiển thị của thành phần lương.
     * Kết quả: Tên thành phần lương.
     */
    String getComponentName();

    /**
     * Chức năng: Lấy hướng tác động của khoản mục (cộng thu nhập hay khấu trừ).
     * Kết quả: Chuỗi phân loại chiều cộng/trừ.
     */
    String getDirection();

    /**
     * Chức năng: Lấy số lượng tính toán của khoản mục (ví dụ: số ngày công, số giờ OT).
     * Kết quả: Số lượng ({@link BigDecimal}).
     */
    BigDecimal getQuantity();

    /**
     * Chức năng: Lấy đơn giá áp dụng cho một đơn vị của thành phần lương.
     * Kết quả: Đơn giá ({@link BigDecimal}).
     */
    BigDecimal getUnitRate();

    /**
     * Chức năng: Lấy hệ số nhân áp dụng (ví dụ: hệ số OT 1.5, 2.0...).
     * Kết quả: Hệ số nhân ({@link BigDecimal}).
     */
    BigDecimal getMultiplier();

    /**
     * Chức năng: Lấy thành tiền cuối cùng của dòng lương.
     * Kết quả: Số tiền ({@link BigDecimal}).
     */
    BigDecimal getAmount();

    /**
     * Chức năng: Lấy diễn giải chi tiết cách tính khoản lương để nhân viên đối chiếu.
     * Kết quả: Chuỗi mô tả công thức hoặc ghi chú diễn giải.
     */
    String getExplanation();
}
