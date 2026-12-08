package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.hrm.enums.*;

/**
 * DTO (Java record) biểu diễn một dòng điều chỉnh lương phát sinh từ quyết định khen thưởng hoặc kỷ luật
 * để đưa vào chi tiết bảng lương trong kỳ.
 *
 * @param sourceKey      Khóa định danh nguồn phát sinh dòng điều chỉnh (tránh tính trùng)
 * @param decisionId     ID của quyết định nhân sự
 * @param decisionNumber Số quyết định
 * @param decisionType   Loại quyết định (khen thưởng hoặc kỷ luật)
 * @param applyDate      Ngày quyết định bắt đầu có hiệu lực áp dụng vào lương
 * @param direction      Chiều tác động lên lương (cộng thêm hoặc khấu trừ)
 * @param amount         Số tiền điều chỉnh tương ứng
 */
public record DecisionPayrollLine(String sourceKey, Long decisionId, String decisionNumber,
        DecisionType decisionType, LocalDate applyDate, DecisionPayrollEffect direction,
        BigDecimal amount) {
}