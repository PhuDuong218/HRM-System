package com.hrm.model;

import com.hrm.enums.BatchStatus;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Entity ánh xạ bảng {@code payroll_batches}, quản lý từng đợt chạy bảng lương (version) thuộc một kỳ lương.
 * {@code @Table} khai báo {@code @UniqueConstraint} đảm bảo trong cùng {@code period_id} không trùng {@code version_no}; kế thừa {@link BaseEntity}.
 */
@Entity
@Table(name = "payroll_batches", uniqueConstraints = {
    @UniqueConstraint(name = "UQ_payroll_batches_period_version", columnNames = {"period_id", "version_no"})
})
public class PayrollBatch extends BaseEntity {

    /** Khóa chính định danh đợt tính lương, tự tăng theo chiến lược {@code IDENTITY}. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "batch_id")
    private Long batchId;

    /** ID kỳ lương ({@code payroll_periods}) mà đợt tính lương này thuộc về (bắt buộc). */
    @Column(name = "period_id", nullable = false)
    private Long periodId;

    /** Số phiên bản chạy lương trong kỳ (mặc định là {@code 1}, tăng dần khi chạy điều chỉnh). */
    @Column(name = "version_no", nullable = false)
    private Integer versionNo = 1;

    /** ID đợt tính lương tiền nhiệm nếu đây là phiên bản điều chỉnh/tính lại lương. */
    @Column(name = "previous_batch_id")
    private Long previousBatchId;

    /** Trạng thái vòng đời của đợt lương (Nháp, Đã khóa, Đã phát hành...); lưu dạng chuỗi enum nhờ {@code @Enumerated(EnumType.STRING)}. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BatchStatus status = BatchStatus.NHAP;

    /** Lý do điều chỉnh bảng lương khi tạo phiên bản mới từ một đợt lương trước đó. */
    @Column(name = "adjustment_reason", length = 1000)
    private String adjustmentReason;

    /** ID người dùng thực hiện khóa bảng lương để ngăn chỉnh sửa dữ liệu đầu vào. */
    @Column(name = "locked_by")
    private Long lockedBy;

    /** Thời điểm bảng lương được khóa. */
    @Column(name = "locked_at")
    private LocalDateTime lockedAt;

    /** ID người dùng thực hiện phát hành phiếu lương chính thức cho nhân viên. */
    @Column(name = "published_by")
    private Long publishedBy;

    /** Thời điểm phát hành bảng lương. */
    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    // --- CONSTRUCTORS ---
    /** Constructor mặc định không tham số phục vụ JPA khởi tạo entity. */
    public PayrollBatch() {
    }

    /**
     * Khởi tạo nhanh một đợt tính lương cho kỳ lương với số phiên bản và trạng thái ban đầu.
     *
     * @param periodId ID kỳ lương áp dụng
     * @param versionNo số phiên bản chạy lương (mặc định {@code 1} nếu truyền {@code null})
     * @param status trạng thái ban đầu của đợt lương (mặc định {@code BatchStatus.NHAP} nếu truyền {@code null})
     */
    public PayrollBatch(Long periodId, Integer versionNo, BatchStatus status) {
        this.periodId = periodId;
        // Gán giá trị mặc định an toàn nếu tham số phiên bản hoặc trạng thái chưa được chỉ định
        this.versionNo = versionNo != null ? versionNo : 1;
        this.status = status != null ? status : BatchStatus.NHAP;
    }

    // --- GETTERS & SETTERS ---
    public Long getBatchId() {
        return batchId;
    }

    public void setBatchId(Long batchId) {
        this.batchId = batchId;
    }

    public Long getPeriodId() {
        return periodId;
    }

    public void setPeriodId(Long periodId) {
        this.periodId = periodId;
    }

    public Integer getVersionNo() {
        return versionNo;
    }

    public void setVersionNo(Integer versionNo) {
        this.versionNo = versionNo;
    }

    public Long getPreviousBatchId() {
        return previousBatchId;
    }

    public void setPreviousBatchId(Long previousBatchId) {
        this.previousBatchId = previousBatchId;
    }

    public BatchStatus getStatus() {
        return status;
    }

    public void setStatus(BatchStatus status) {
        this.status = status;
    }

    public String getAdjustmentReason() {
        return adjustmentReason;
    }

    public void setAdjustmentReason(String adjustmentReason) {
        this.adjustmentReason = adjustmentReason;
    }

    public Long getLockedBy() {
        return lockedBy;
    }

    public void setLockedBy(Long lockedBy) {
        this.lockedBy = lockedBy;
    }

    public LocalDateTime getLockedAt() {
        return lockedAt;
    }

    public void setLockedAt(LocalDateTime lockedAt) {
        this.lockedAt = lockedAt;
    }

    public Long getPublishedBy() {
        return publishedBy;
    }

    public void setPublishedBy(Long publishedBy) {
        this.publishedBy = publishedBy;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(LocalDateTime publishedAt) {
        this.publishedAt = publishedAt;
    }
}