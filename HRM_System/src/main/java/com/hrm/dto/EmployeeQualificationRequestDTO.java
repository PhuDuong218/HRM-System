package com.hrm.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * DTO tiếp nhận dữ liệu đầu vào khi thêm mới hoặc cập nhật bằng cấp/trình độ của nhân viên.
 * Kết hợp các ràng buộc kiểm tra dữ liệu (@NotNull, @Min, @Size, @PastOrPresent) và cờ theo dõi việc cập nhật ngày hiệu lực.
 */
public class EmployeeQualificationRequestDTO {
    // Ngày cấp chứng chỉ/bằng cấp, bắt buộc không vượt quá ngày hiện tại (@PastOrPresent)
    @jakarta.validation.constraints.PastOrPresent private java.time.LocalDate issuedDate;
    private java.time.LocalDate expiryDate;
    // Cờ đánh dấu payload có gửi kèm ngày cấp hoặc ngày hết hạn để phục vụ cập nhật từng phần (PUT/PATCH)
    private boolean validityProvided;
    /**
     * Kiểm tra xem request có truyền thông tin ngày hiệu lực (issuedDate hoặc expiryDate) hay không.
     */
    public boolean hasValidityDates(){return validityProvided;}
    public java.time.LocalDate getIssuedDate(){return issuedDate;}
    public void setIssuedDate(java.time.LocalDate value){issuedDate=value;validityProvided=true;}
    public java.time.LocalDate getExpiryDate(){return expiryDate;}
    public void setExpiryDate(java.time.LocalDate value){expiryDate=value;validityProvided=true;}

    // ID cấp bậc trình độ chuyên môn, bắt buộc chọn (@NotNull)
    @NotNull(message = "Phai chon cap trinh do")
    private Long qualificationLevelId;

    // Chuyên ngành đào tạo, giới hạn tối đa 200 ký tự (@Size)
    @Size(max = 200)
    private String major;

    // Tên cơ sở đào tạo / trường học, giới hạn tối đa 300 ký tự (@Size)
    @Size(max = 300)
    private String institution;

    // Năm tốt nghiệp, tối thiểu từ năm 1900 (@Min)
    @Min(value = 1900, message = "Nam tot nghiep khong hop le")
    private Integer graduationYear;

    // Số hiệu văn bằng/chứng chỉ, tối đa 100 ký tự (@Size)
    @Size(max = 100)
    private String certificateNumber;

    // POST mac dinh false. PUT null = khong doi trang thai chinh.
    private Boolean isPrimary;

    // Lý do thêm hoặc chỉnh sửa thông tin bằng cấp (phục vụ ghi nhật ký audit)
    @Size(max = 1000)
    private String reason;

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public Long getQualificationLevelId() { return qualificationLevelId; }
    public void setQualificationLevelId(Long value) { this.qualificationLevelId = value; }
    public String getMajor() { return major; }
    public void setMajor(String value) { this.major = value; }
    public String getInstitution() { return institution; }
    public void setInstitution(String value) { this.institution = value; }
    public Integer getGraduationYear() { return graduationYear; }
    public void setGraduationYear(Integer value) { this.graduationYear = value; }
    public String getCertificateNumber() { return certificateNumber; }
    public void setCertificateNumber(String value) { this.certificateNumber = value; }
    public Boolean getIsPrimary() { return isPrimary; }
    public void setIsPrimary(Boolean value) { this.isPrimary = value; }
}
