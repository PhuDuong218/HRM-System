package com.hrm.dto;

/**
 * DTO (Record) trả về thông tin chi tiết của một loại phụ cấp cho phía client.
 * Bao gồm: mã/tên loại phụ cấp (typeCode, typeName), mô tả (description),
 * trạng thái hoạt động (isActive), cờ chịu thuế TNCN (isTaxable) và tính BHXH (countsForSocialInsurance).
 */
public record AllowanceTypeResponse(Long allowanceTypeId,String typeCode,
        String typeName,String description,Boolean isActive,
        boolean isTaxable, boolean countsForSocialInsurance) {}
