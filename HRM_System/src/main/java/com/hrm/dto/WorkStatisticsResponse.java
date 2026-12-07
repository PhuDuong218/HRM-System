
package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Attendance counts are confirmed records (possibly several shifts per
 * employee/day).
 * Leave hours are elapsed approved leave time, not paid or scheduled working
 * hours.
 * Overtime hours use confirmed actual time, with breaks allocated
 * proportionally to the period.
 */
/**
 * Record DTO trả về số liệu thống kê công, nghỉ phép và tăng ca của nhân viên trong một giai đoạn.
 * Bao gồm: fromDate/toDate (khoảng ngày thống kê), confirmedWorkDays (số lượt đi làm đã xác nhận, có thể gồm nhiều ca/ngày),
 * confirmedAbsentDays (số ngày vắng đã xác nhận), approvedLeaveRequests & approvedLeaveHours (số đơn và tổng giờ nghỉ phép thực tế đã duyệt),
 * approvedOvertimeRequests & approvedOvertimeHours (số đơn và tổng giờ tăng ca thực tế đã xác nhận, đã phân bổ thời gian nghỉ theo tỷ lệ).
 */
public record WorkStatisticsResponse(
                LocalDate fromDate,
                LocalDate toDate,
                long confirmedWorkDays,
                long confirmedAbsentDays,
                long approvedLeaveRequests,
                BigDecimal approvedLeaveHours,
                long approvedOvertimeRequests,
                BigDecimal approvedOvertimeHours) {
}
