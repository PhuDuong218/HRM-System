package com.hrm.dto;

/**
 * DTO (Java record) trả về thông tin chi tiết của loại hợp đồng lao động cho phía client.
 *
 * @param contractTypeId ID định danh của loại hợp đồng
 * @param typeCode       Mã loại hợp đồng
 * @param typeName       Tên loại hợp đồng
 * @param isActive       Trạng thái đang hoạt động hay đã ngừng áp dụng
 * @param termKind       Phân loại thời hạn hợp đồng (ContractTermKind)
 * @param maxMonths      Số tháng hiệu lực tối đa của hợp đồng (nếu có thời hạn)
 */
public record ContractTypeResponse(
    Long contractTypeId, String typeCode, String typeName, Boolean isActive, com.hrm.enums.ContractTermKind termKind, Integer maxMonths
) {}