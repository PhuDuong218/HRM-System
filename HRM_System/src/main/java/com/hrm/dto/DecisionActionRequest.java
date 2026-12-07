package com.hrm.dto;
import jakarta.validation.constraints.*;
/**
 * DTO (Java record) nhận lý do khi thực hiện các hành động xử lý quyết định nhân sự
 * (như phê duyệt, từ chối hoặc hủy quyết định khen thưởng/kỷ luật).
 *
 * @param reason Lý do thực hiện thao tác (@NotBlank, tối đa 500 ký tự)
 */
public record DecisionActionRequest(@NotBlank @Size(max=500) String reason) {}