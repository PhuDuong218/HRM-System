package com.hrm.dto;

import java.time.LocalDate;

/**
 * DTO (Record) cảnh báo danh sách nhân viên đang làm việc nhưng chưa có hợp đồng lao động còn hiệu lực.
 * Cung cấp ngày hết hạn hợp đồng gần nhất, số ngày quá hạn, cờ quá hạn trên 30 ngày (overdueOver30) và ngày bắt đầu hợp đồng kế tiếp (nếu đã ký chờ hiệu lực).
 */
public record EmployeeWithoutActiveContractResponse(
        Long employeeId, String employeeCode, String employeeName,
        LocalDate lastContractEndDate, Long overdueDays, boolean overdueOver30,
        LocalDate nextContractStart) {}
