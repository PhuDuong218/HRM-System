package com.hrm.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Entity đại diện cho Chức vụ / Vị trí công việc (Position) trong cơ cấu tổ chức doanh nghiệp.
 * {@code @Entity} và {@code @Table(name = "positions")} ánh xạ lớp tới bảng {@code positions};
 * lớp kế thừa {@code BaseEntity} để tự động quản lý thông tin audit (ngày tạo, cập nhật...).
 */
@Entity
@Table(name = "positions")
public class Position extends BaseEntity { // Kế thừa toàn bộ cột từ BaseEntity

    /** Khóa chính tự tăng của chức vụ. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "position_id")
    private Long positionId;

    /** Mã chức vụ duy nhất ({@code unique = true}), không được trùng lặp giữa các vị trí. */
    @Column(name = "position_code", unique = true, nullable = false, length = 50)
    private String positionCode;

    /** Tên chức vụ hiển thị (ví dụ: Trưởng phòng, Lập trình viên). */
    @Column(name = "position_name", nullable = false, length = 200)
    private String positionName;

    /** Mô tả công việc và trách nhiệm của chức vụ. */
    @Column(name = "description", length = 1000)
    private String description;

    /** Trạng thái hiệu lực của chức vụ ({@code true}: đang áp dụng, {@code false}: ngừng sử dụng). */
    @Column(name = "is_active", nullable = false)
    private Boolean isActive;

    // --- CONSTRUCTORS ---
    /**
     * Chức năng: Constructor mặc định không tham số phục vụ cơ chế khởi tạo Entity của JPA/Hibernate.
     * Đầu vào: Không có.
     * Kết quả: Tạo đối tượng Position rỗng.
     */
    public Position() {
    }

    // public Position(String positionCode, String positionName, String description, Boolean isActive) {
    //     this.positionCode = positionCode;
    //     this.positionName = positionName;
    //     this.description = description;
    //     this.isActive = isActive;
    // }

    public Long getPositionId() {
        return positionId;
    }

    public String getPositionCode() {
        return positionCode;
    }

    public void setPositionCode(String positionCode) {
        this.positionCode = positionCode;
    }

    public String getPositionName() {
        return positionName;
    }

    public void setPositionName(String positionName) {
        this.positionName = positionName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }

    public void setPositionId(Long positionId) {
    this.positionId = positionId;
}
}
    


    

