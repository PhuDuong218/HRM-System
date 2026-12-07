package com.hrm.dto;

/**
 * DTO (Record) biểu diễn thông tin danh mục loại nghỉ phép trả về cho Client (ví dụ: nghỉ phép năm, nghỉ ốm, nghỉ không lương).
 * @param leaveTypeId ID loại nghỉ phép
 * @param typeCode Mã loại nghỉ phép (duy nhất)
 * @param typeName Tên loại nghỉ phép hiển thị
 * @param isPaid Đánh dấu loại nghỉ có hưởng lương hay không
 * @param isActive Trạng thái đang kích hoạt/sử dụng của loại nghỉ
 */
public record LeaveTypeDTO(
        Long leaveTypeId,
        String typeCode,
        String typeName,
        Boolean isPaid,
        Boolean isActive
) {
}