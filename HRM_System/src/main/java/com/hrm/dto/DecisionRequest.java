package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.hrm.enums.*;
import jakarta.validation.constraints.*;

/**
 * DTO (Java record) nhận dữ liệu đầu vào khi lập mới hoặc cập nhật quyết định khen thưởng/kỷ luật.
 * Kết hợp các ràng buộc Jakarta Validation để kiểm tra tính hợp lệ của ngày ban hành, số tiền và lý do.
 */
public record DecisionRequest(
        // ID nhân viên chịu tác động của quyết định (bắt buộc, phải là số dương)
        @NotNull @Positive Long employeeId,
        // Số hiệu quyết định (tối đa 50 ký tự, chỉ chứa chữ không dấu, số, _ hoặc -)
        @Size(max = 50) @Pattern(regexp = "[A-Za-z0-9_-]*") String decisionNumber,
        // Loại quyết định (khen thưởng, kỷ luật...) - bắt buộc
        @NotNull DecisionType decisionType,
        // Nội dung chi tiết quyết định (bắt buộc, tối đa 2000 ký tự)
        @NotBlank @Size(max = 2000) String content,
        // Ngày ban hành quyết định (bắt buộc, không được là ngày trong tương lai)
        @NotNull @PastOrPresent LocalDate issuedDate,
        // Mức độ/chiều ảnh hưởng đến bảng lương (cộng, trừ hoặc không ảnh hưởng) - bắt buộc
        @NotNull DecisionPayrollEffect payrollEffect,
        // Số tiền thưởng hoặc phạt (lớn hơn 0, tối đa 15 chữ số phần nguyên và 4 chữ số thập phân)
        @DecimalMin("0.0001") @Digits(integer = 15, fraction = 4) BigDecimal amount,
        // Ngày bắt đầu áp dụng hiệu lực tính lương
        LocalDate applyDate,
        // Lý do lập/sửa quyết định phục vụ quy trình duyệt và lưu vết (bắt buộc, tối đa 500 ký tự)
        @NotBlank @Size(max = 500) String reason,
        // Hình thức kỷ luật áp dụng (nếu là quyết định kỷ luật)
        DisciplineForm disciplineForm,
        // Ngày xảy ra hành vi vi phạm (nếu là quyết định kỷ luật)
        LocalDate violationDate,
        // Số tháng kéo dài thời hạn nâng lương do kỷ luật (từ 1 đến 6 tháng)
        @Min(1) @Max(6) Integer salaryIncreaseDelayMonths,
        // Mã danh mục khen thưởng (nếu áp dụng theo mức thưởng chuẩn, tối đa 30 ký tự)
        @Size(max = 30) String rewardCode) {
    /**
     * Constructor rút gọn hỗ trợ các luồng gọi cũ chưa truyền {@code rewardCode}.
     * Gọi constructor chính của record với {@code rewardCode} mặc định là {@code null}.
     */
    public DecisionRequest(Long employeeId, String decisionNumber, DecisionType decisionType, String content,
            LocalDate issuedDate, DecisionPayrollEffect payrollEffect, BigDecimal amount, LocalDate applyDate,
            String reason, DisciplineForm disciplineForm, LocalDate violationDate, Integer salaryIncreaseDelayMonths) {
        this(employeeId, decisionNumber, decisionType, content, issuedDate, payrollEffect, amount, applyDate,
                reason, disciplineForm, violationDate, salaryIncreaseDelayMonths, null);
    }
}
