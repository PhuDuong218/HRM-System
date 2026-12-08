
package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * DTO (Record) đại diện cho thông tin hạn mức phép (quỹ ngày/giờ nghỉ) của nhân viên theo từng loại nghỉ và kỳ áp dụng.
 * Dùng để trả dữ liệu ra API cho màn hình quản lý và tra cứu phép tồn của nhân viên.
 * @param entitlementId ID bản ghi hạn mức phép
 * @param employeeId ID nhân viên được cấp phép
 * @param employeeName Họ tên nhân viên
 * @param leaveTypeId ID loại nghỉ phép
 * @param leaveTypeName Tên loại nghỉ phép
 * @param periodStart Ngày bắt đầu kỳ hiệu lực
 * @param periodEnd Ngày kết thúc kỳ hiệu lực
 * @param entitledHours Tổng số giờ nghỉ được cấp trong kỳ
 */
public record LeaveEntitlementDTO(
        Long entitlementId,
        Long employeeId,
        String employeeName,
        Long leaveTypeId,
        String leaveTypeName,
        LocalDate periodStart,
        LocalDate periodEnd,
        BigDecimal entitledHours
) {
}
