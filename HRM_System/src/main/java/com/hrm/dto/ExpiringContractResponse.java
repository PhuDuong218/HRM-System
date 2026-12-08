package com.hrm.dto;

import java.time.LocalDate;

/**
 * DTO (Record) trả về danh sách hợp đồng lao động sắp hết hạn để bộ phận HR theo dõi và gia hạn kịp thời.
 * Gồm mã hợp đồng, thông tin nhân viên, ngày hết hạn (endDate) và số ngày còn lại đến khi hết hạn (daysLeft).
 */
public record ExpiringContractResponse(
        Long contractId, Long employeeId, String employeeCode, String employeeName,
        LocalDate endDate, long daysLeft) {}
