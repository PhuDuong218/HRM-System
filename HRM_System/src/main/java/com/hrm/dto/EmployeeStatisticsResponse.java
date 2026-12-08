package com.hrm.dto;

import com.hrm.repository.projection.EmployeeStatisticsRow;

import java.util.List;

/**
 * DTO (Record) trả về kết quả thống kê nhân sự tổng hợp cho màn hình Dashboard/Báo cáo.
 * Dữ liệu được nhóm theo 4 tiêu chí: phòng ban, chức vụ, trạng thái làm việc và trình độ chuyên môn.
 */
public record EmployeeStatisticsResponse(
        List<EmployeeStatisticsRow> byDepartment,
        List<EmployeeStatisticsRow> byPosition,
        List<EmployeeStatisticsRow> byStatus,
        List<EmployeeStatisticsRow> byQualification) {
}
