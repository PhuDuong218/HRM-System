package com.hrm.dto;

import java.time.LocalDate;
import com.hrm.enums.ContractStatus;

/**
 * DTO (Record) trả về thông tin chi tiết hợp đồng lao động cho phía client.
 * Kết hợp thông tin hợp đồng, nhân viên liên quan và các phân loại nghiệp vụ (trạng thái, thời hạn, thử việc).
 */
public record ContractResponse(
    // ID hợp đồng trong hệ thống
    Long contractId,
    // ID nhân viên sở hữu hợp đồng
    Long employeeId,
    // Mã nhân viên
    String employeeCode,
    // Họ tên nhân viên
    String employeeName,
    // ID loại hợp đồng
    Long contractTypeId,
    // Tên loại hợp đồng
    String contractTypeName,
    // Số hiệu hợp đồng
    String contractNumber,
    // Ngày ký hợp đồng
    LocalDate signedDate,
    // Ngày bắt đầu hiệu lực
    LocalDate startDate,
    // Ngày kết thúc hiệu lực (null nếu không xác định thời hạn)
    LocalDate endDate,
    // Trạng thái hiện tại của hợp đồng (hiệu lực, hết hạn, đã chấm dứt...)
    ContractStatus status,
    // Loại thời hạn hợp đồng (termKind) và nhóm thử việc áp dụng (probationGroup)
    com.hrm.enums.ContractTermKind termKind, com.hrm.enums.ProbationGroup probationGroup,
    // Phân loại lý do chấm dứt hợp đồng (nếu hợp đồng đã bị chấm dứt)
    com.hrm.enums.TerminationReasonType reasonType
) {}
