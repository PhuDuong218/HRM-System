package com.hrm.dto;

/**
 * DTO (Record) biểu diễn thông tin trình độ chuyên môn / bằng cấp của nhân viên trả về cho client.
 * Bao gồm thông tin cấp bậc, chuyên ngành, nơi đào tạo, trạng thái hiệu lực chứng chỉ và thứ tự ưu tiên bằng cấp.
 */
public record EmployeeQualificationDTO(
        Long employeeQualificationId,
        Long employeeId,
        Long qualificationLevelId,
        String levelCode,
        String levelName,
        String major,
        String institution,
        Integer graduationYear,
        String certificateNumber,
        // Cờ bằng cấp chính và thời hạn hiệu lực chứng chỉ (nếu có)
        Boolean isPrimary, java.time.LocalDate issuedDate, java.time.LocalDate expiryDate,
        // Trạng thái hiệu lực, thứ tự xếp hạng trình độ và cờ đánh dấu bằng cấp cao nhất
        String validityStatus, Integer rankOrder, Boolean highest) {
    /**
     * Constructor rút gọn dùng cho các truy vấn không có ngày cấp/hết hạn, mặc định trạng thái hiệu lực là "NO_EXPIRY".
     */
    public EmployeeQualificationDTO(Long id,Long employee,Long level,String code,String name,String major,String institution,Integer year,String number,Boolean primary){
        this(id,employee,level,code,name,major,institution,year,number,primary,null,null,"NO_EXPIRY",null,false);
    }
}
