package com.hrm.dto;

/**
 * DTO (Java Record) trả về thông tin danh mục Trình độ học vấn / Chuyên môn của nhân sự.
 * Chứa mã trình độ, tên trình độ, mô tả, trạng thái hoạt động và thứ tự sắp xếp (rankOrder).
 */
public record QualificationLevelDTO(
        Long qualificationLevelId,
        String levelCode,
        String levelName,
        String description,
        Boolean isActive,Integer rankOrder) {
    /**
     * Constructor rút gọn tương thích ngược khi không truyền thứ tự sắp xếp (mặc định rankOrder = null).
     */
    public QualificationLevelDTO(Long id,String code,String name,String description,Boolean active){this(id,code,name,description,active,null);}
}
