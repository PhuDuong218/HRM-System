package com.hrm.dto;

import com.hrm.enums.DecisionApprovalStatus;
import com.hrm.enums.DecisionPayrollEffect;
import com.hrm.enums.DecisionType;
import com.hrm.enums.DisciplineForm;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * DTO (Record) trả về danh sách các quyết định khen thưởng hoặc kỷ luật của nhân viên đang đăng nhập.
 * Thể hiện đầy đủ nội dung quyết định, trạng thái phê duyệt và tác động lên kỳ tính lương (thưởng/phạt/hoãn tăng lương).
 * @param decisionId ID quyết định nhân sự
 * @param decisionNumber Số quyết định
 * @param decisionType Loại quyết định (khen thưởng hay kỷ luật)
 * @param content Nội dung chi tiết quyết định
 * @param issuedDate Ngày ban hành quyết định
 * @param approvalStatus Trạng thái phê duyệt quyết định
 * @param payrollEffect Hình thức tác động vào bảng lương (cộng thưởng, khấu trừ hoặc không ảnh hưởng)
 * @param amount Số tiền thưởng hoặc khấu trừ (nếu có)
 * @param applyDate Ngày áp dụng vào tính lương
 * @param disciplineForm Hình thức kỷ luật (nếu là quyết định kỷ luật)
 * @param violationDate Ngày xảy ra vi phạm
 * @param salaryIncreaseDelayMonths Số tháng kéo dài thời hạn nâng lương (nếu có)
 */
public record MyDecisionResponse(
        Long decisionId, String decisionNumber, DecisionType decisionType, String content, LocalDate issuedDate,
        DecisionApprovalStatus approvalStatus, DecisionPayrollEffect payrollEffect, BigDecimal amount,
        LocalDate applyDate, DisciplineForm disciplineForm, LocalDate violationDate, Integer salaryIncreaseDelayMonths) {}
