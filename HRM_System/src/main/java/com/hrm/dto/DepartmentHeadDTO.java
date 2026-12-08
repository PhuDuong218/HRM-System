package com.hrm.dto;

import java.time.LocalDate;

/**
 * DTO (Java record) biểu diễn thông tin phân công hoặc lịch sử bổ nhiệm trưởng phòng ban.
 *
 * @param assignmentId  ID bản ghi phân công trưởng phòng
 * @param departmentId  ID phòng ban được bổ nhiệm
 * @param employeeId    ID nhân viên đảm nhận vai trò trưởng phòng
 * @param employeeCode  Mã nhân viên của trưởng phòng
 * @param fullName      Họ tên đầy đủ của trưởng phòng
 * @param effectiveFrom Ngày bắt đầu hiệu lực giữ chức vụ
 * @param effectiveTo   Ngày kết thúc hiệu lực (null nếu vẫn đang đương nhiệm)
 */
public record DepartmentHeadDTO(Long assignmentId, Long departmentId, Long employeeId,
        String employeeCode, String fullName, LocalDate effectiveFrom, LocalDate effectiveTo) {}
