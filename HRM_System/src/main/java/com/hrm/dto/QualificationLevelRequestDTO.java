package com.hrm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * DTO nhận dữ liệu tạo mới hoặc cập nhật danh mục Trình độ học vấn / Chuyên môn.
 * Áp dụng Bean Validation cho mã trình độ, tên trình độ, mô tả và thứ tự bậc trình độ.
 */
// PUT yeu cau day du ma + ten; ma khong duoc doi sau khi tao.
public class QualificationLevelRequestDTO {
    // Thứ tự sắp xếp cấp bậc trình độ (giá trị hợp lệ từ 0 đến 1000)
    @jakarta.validation.constraints.Min(0) @jakarta.validation.constraints.Max(1000)
    private Integer rankOrder;
    public Integer getRankOrder(){return rankOrder;}
    public void setRankOrder(Integer value){rankOrder=value;}

    // Mã trình độ bắt buộc nhập, tối đa 50 ký tự
    @NotBlank(message = "Ma trinh do khong duoc de trong")
    @Size(max = 50)
    private String levelCode;

    // Tên trình độ bắt buộc nhập, tối đa 200 ký tự
    @NotBlank(message = "Ten trinh do khong duoc de trong")
    @Size(max = 200)
    private String levelName;

    // Mô tả chi tiết trình độ (không bắt buộc, tối đa 1000 ký tự)
    @Size(max = 1000)
    private String description;

    // Trạng thái kích hoạt sử dụng trong hệ thống
    // POST mac dinh true. PUT bo trong thi giu nguyen.
    private Boolean isActive;

    public String getLevelCode() { return levelCode; }
    public void setLevelCode(String value) { this.levelCode = value; }
    public String getLevelName() { return levelName; }
    public void setLevelName(String value) { this.levelName = value; }
    public String getDescription() { return description; }
    public void setDescription(String value) { this.description = value; }
    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean value) { this.isActive = value; }
}
