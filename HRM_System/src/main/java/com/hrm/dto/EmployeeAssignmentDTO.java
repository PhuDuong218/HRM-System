
package com.hrm.dto;

import java.time.LocalDate;

/**
 * DTO (dạng Java record) biểu diễn thông tin phân công công tác của nhân viên tại phòng ban và chức vụ cụ thể.
 * Chứa ID bản ghi phân công (assignmentId), thông tin nhân viên (employeeId, employeeCode, employeeName),
 * thông tin phòng ban (departmentId, departmentName), chức vụ (positionId, positionName)
 * và khoảng thời gian hiệu lực (effectiveFrom, effectiveTo).
 */
public record EmployeeAssignmentDTO(
        Long assignmentId,
        Long employeeId,
        String employeeCode,
        String employeeName,
        Long departmentId,
        String departmentName,
        Long positionId,
        String positionName,
        LocalDate effectiveFrom,
        LocalDate effectiveTo
) {
}
