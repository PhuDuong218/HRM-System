package com.hrm.dto;
import java.time.LocalDate;
import jakarta.validation.constraints.*;
/**
 * DTO (dạng Java record) tiếp nhận yêu cầu chấm dứt làm việc / cho nhân viên nghỉ việc trực tiếp.
 * Các trường bắt buộc:
 * - reason (@NotBlank, @Size max 1000): Lý do nghỉ việc.
 * - lastWorkingDate (@NotNull): Ngày làm việc cuối cùng của nhân viên.
 * - decisionType (@NotNull): Phân loại hình thức quyết định nghỉ việc (enum DecisionType).
 * - decisionNumber (@NotBlank, @Size max 100): Số hiệu quyết định chấm dứt hợp đồng/nghỉ việc.
 */
public record DirectTerminationRequest(@NotBlank @Size(max=1000) String reason,
 @NotNull LocalDate lastWorkingDate,
 @NotNull DecisionType decisionType,
 @NotBlank @Size(max=100) String decisionNumber) {
 /**
  * Enum phân loại căn cứ pháp lý của quyết định nghỉ việc:
  * MUTUAL_AGREEMENT (Thỏa thuận chấm dứt hai bên), CONTRACT_EXPIRY (Hết hạn hợp đồng),
  * EMPLOYEE_RESIGNATION (Nhân viên xin nghỉ), EMPLOYER_DECISION (Quyết định từ công ty), OTHER (Hình thức khác).
  */
 public enum DecisionType {MUTUAL_AGREEMENT,CONTRACT_EXPIRY,EMPLOYEE_RESIGNATION,EMPLOYER_DECISION,OTHER}
}
