package com.hrm.model;

import java.time.LocalDateTime;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
/**
 * Lớp cơ sở trừu tượng dùng chung cho các Entity trong hệ thống HRM để lưu thông tin audit (người tạo/sửa, thời gian)
 * và kiểm soát phiên bản bản ghi (Optimistic Locking).
 * Sử dụng {@code @MappedSuperclass} để các lớp con kế thừa trực tiếp các cột ánh xạ xuống bảng cơ sở dữ liệu.
 */
@MappedSuperclass // Báo cho Hibernate biết đây là class cha chứa các cột chung
public abstract class BaseEntity {

    // Thời điểm tạo bản ghi; bắt buộc có và không cho phép sửa lại sau khi khởi tạo (updatable = false)
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // Thời điểm cập nhật bản ghi gần nhất
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    // ID tài khoản người tạo bản ghi
    @Column(name = "created_by")
    private Long createdBy;

    // ID tài khoản người cập nhật bản ghi gần nhất
    @Column(name = "updated_by")
    private Long updatedBy;

    // Khóa lạc quan (@Version) chống xung đột ghi đè đồng thời; @Generated cùng insertable/updatable = false báo Hibernate giá trị row_version do DB tự sinh khi INSERT/UPDATE
    @Version
@Generated(event = {EventType.INSERT, EventType.UPDATE})
@Column(name = "row_version", insertable = false, updatable = false)
private byte[] rowVersion;

    // TODO: Generate Getters and Setters cho 5 biến này
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }

    public byte[] getRowVersion() {
        return rowVersion;
    }
    
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public void setCreatedBy(Long createdBy) {
        this.createdBy = createdBy;
    }

    public void setUpdatedBy(Long updatedBy) {
        this.updatedBy = updatedBy;
    }

    public void setRowVersion(byte[] rowVersion) {
        this.rowVersion = rowVersion;
    }
}