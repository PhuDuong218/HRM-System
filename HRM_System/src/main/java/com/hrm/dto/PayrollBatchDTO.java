package com.hrm.dto;

import com.hrm.enums.BatchStatus;
import java.time.LocalDateTime;

/**
 * DTO đại diện cho một đợt tính lương (payroll batch) thuộc một kỳ lương.
 * Hỗ trợ quản lý phiên bản tính lương (version) khi điều chỉnh, theo dõi trạng thái khóa sổ và phát hành phiếu lương.
 */
public class PayrollBatchDTO {
    // ID định danh duy nhất của đợt tính lương
    private Long batchId;
    // ID kỳ lương mà đợt tính lương này trực thuộc
    private Long periodId;
    // Số thứ tự phiên bản của đợt lương (tăng dần khi tạo đợt điều chỉnh)
    private Integer versionNo;
    // ID của đợt tính lương gốc trước đó nếu đây là đợt điều chỉnh
    private Long previousBatchId;
    // Trạng thái xử lý hiện tại của đợt lương (DRAFT, CALCULATED, LOCKED, PUBLISHED...)
    private BatchStatus status;
    // Lý do điều chỉnh bảng lương (bắt buộc khi tạo phiên bản mới sau khi đã khóa/phát hành)
    private String adjustmentReason;
    // ID người dùng thực hiện khóa bảng lương và thời điểm khóa
    private Long lockedBy;
    private LocalDateTime lockedAt;
    // ID người dùng thực hiện công bố phiếu lương và thời điểm công bố
    private Long publishedBy;
    private LocalDateTime publishedAt;

    /**
     * Chức năng: Khởi tạo đối tượng PayrollBatchDTO rỗng phục vụ deserialize JSON hoặc mapping dữ liệu.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Tạo thể hiện mặc định với các trường chưa gán giá trị.
     */
    public PayrollBatchDTO() {}

    /**
     * Chức năng: Khởi tạo đầy đủ thông tin cho một đợt tính lương để trả về từ Service/Controller.
     * Đầu vào: Thông tin định danh đợt/kỳ lương, phiên bản, trạng thái, lý do điều chỉnh và dấu vết khóa/công bố.
     * Xử lý & Kết quả: Gán toàn bộ giá trị đầu vào vào các thuộc tính tương ứng của DTO.
     */
    public PayrollBatchDTO(Long batchId, Long periodId, Integer versionNo, Long previousBatchId,
                           BatchStatus status, String adjustmentReason, Long lockedBy,
                           LocalDateTime lockedAt, Long publishedBy, LocalDateTime publishedAt) {
        this.batchId = batchId;
        this.periodId = periodId;
        this.versionNo = versionNo;
        this.previousBatchId = previousBatchId;
        this.status = status;
        this.adjustmentReason = adjustmentReason;
        this.lockedBy = lockedBy;
        this.lockedAt = lockedAt;
        this.publishedBy = publishedBy;
        this.publishedAt = publishedAt;
    }

    public Long getBatchId() { return batchId; }
    public void setBatchId(Long batchId) { this.batchId = batchId; }

    public Long getPeriodId() { return periodId; }
    public void setPeriodId(Long periodId) { this.periodId = periodId; }

    public Integer getVersionNo() { return versionNo; }
    public void setVersionNo(Integer versionNo) { this.versionNo = versionNo; }

    public Long getPreviousBatchId() { return previousBatchId; }
    public void setPreviousBatchId(Long previousBatchId) { this.previousBatchId = previousBatchId; }

    public BatchStatus getStatus() { return status; }
    public void setStatus(BatchStatus status) { this.status = status; }

    public String getAdjustmentReason() { return adjustmentReason; }
    public void setAdjustmentReason(String adjustmentReason) { this.adjustmentReason = adjustmentReason; }

    public Long getLockedBy() { return lockedBy; }
    public void setLockedBy(Long lockedBy) { this.lockedBy = lockedBy; }

    public LocalDateTime getLockedAt() { return lockedAt; }
    public void setLockedAt(LocalDateTime lockedAt) { this.lockedAt = lockedAt; }

    public Long getPublishedBy() { return publishedBy; }
    public void setPublishedBy(Long publishedBy) { this.publishedBy = publishedBy; }

    public LocalDateTime getPublishedAt() { return publishedAt; }
    public void setPublishedAt(LocalDateTime publishedAt) { this.publishedAt = publishedAt; }
}