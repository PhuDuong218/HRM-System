
package com.hrm.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Entity danh mục trình độ chuyên môn / bằng cấp của nhân viên (ví dụ: Đại học, Thạc sĩ, Kỹ sư).
 * Sử dụng @Entity, @Table(name = "qualification_levels") và kế thừa BaseEntity để lưu vết thời gian tạo/cập nhật.
 */
@Entity
@Table(name = "qualification_levels")
public class QualificationLevel extends BaseEntity {

    /** Khóa chính tự tăng định danh cấp trình độ chuyên môn. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "qualification_level_id")
    private Long qualificationLevelId;

    /** Mã trình độ chuyên môn (bắt buộc, tối đa 50 ký tự). */
    @Column(name = "level_code", nullable = false, length = 50)
    private String levelCode;

    /** Tên hiển thị của trình độ chuyên môn (bắt buộc, tối đa 200 ký tự). */
    @Column(name = "level_name", nullable = false, length = 200)
    private String levelName;

    /** Mô tả chi tiết về bậc trình độ hoặc tiêu chuẩn áp dụng. */
    @Column(name = "description", length = 1000)
    private String description;

    /** Cờ trạng thái còn hiệu lực sử dụng trong danh mục (mặc định true). */
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    public Long getQualificationLevelId() {
        return qualificationLevelId;
    }

    public void setQualificationLevelId(Long qualificationLevelId) {
        this.qualificationLevelId = qualificationLevelId;
    }

    public String getLevelCode() {
        return levelCode;
    }

    public void setLevelCode(String levelCode) {
        this.levelCode = levelCode;
    }

    public String getLevelName() {
        return levelName;
    }

    public void setLevelName(String levelName) {
        this.levelName = levelName;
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

}
