package com.hrm.dto;

import com.hrm.enums.ContractStatus;
import com.hrm.enums.ContractTermKind;
import com.hrm.enums.ProbationGroup;
import com.hrm.enums.TerminationReasonType;
import java.time.LocalDate;

/**
 * DTO (Record) trả về thông tin tóm tắt hợp đồng lao động của nhân viên đang đăng nhập.
 * Bao gồm số hợp đồng, loại hình, thời hạn, nhóm thử việc, ngày hiệu lực, trạng thái và lý do chấm dứt (nếu có).
 * @param contractId ID hợp đồng lao động
 * @param contractNumber Số/mã hợp đồng
 * @param contractTypeId ID loại hợp đồng
 * @param contractTypeName Tên loại hợp đồng
 * @param termKind Loại thời hạn hợp đồng (xác định thời hạn / không xác định thời hạn)
 * @param probationGroup Nhóm thời gian thử việc (nếu là hợp đồng thử việc)
 * @param signedDate Ngày ký hợp đồng
 * @param startDate Ngày bắt đầu hiệu lực
 * @param endDate Ngày hết hạn hợp đồng
 * @param status Trạng thái hiện tại của hợp đồng (hiệu lực, hết hạn, đã chấm dứt...)
 * @param reasonType Phân loại lý do chấm dứt hợp đồng (nếu đã kết thúc)
 */
public record MyContractResponse(
        Long contractId, String contractNumber, Long contractTypeId, String contractTypeName,
        ContractTermKind termKind, ProbationGroup probationGroup, LocalDate signedDate,
        LocalDate startDate, LocalDate endDate, ContractStatus status, TerminationReasonType reasonType) {}
