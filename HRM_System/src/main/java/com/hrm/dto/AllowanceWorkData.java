package com.hrm.dto;
import java.time.LocalDate;
import java.util.List;
/**
 * DTO (Record) đóng gói dữ liệu ngày công đủ điều kiện hưởng phụ cấp của nhân viên trong một kỳ.
 * Gồm mã nhân viên (employeeId), khoảng thời gian (from - to), danh sách ngày hợp lệ (days),
 * nguồn tham chiếu chấm công (sourceReference) và phiên bản chính sách áp dụng (policyVersion).
 */
public record AllowanceWorkData(Long employeeId,LocalDate from,LocalDate to,
        List<EligibleAllowanceDay> days,String sourceReference,String policyVersion) {}