package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * DTO (Java record) tổng hợp kết quả ảnh hưởng lương từ các quyết định nhân sự
 * của một nhân viên trong một kỳ lương nhất định.
 *
 * @param employeeId        ID nhân viên được tính toán
 * @param periodId          ID kỳ lương đang tổng hợp
 * @param from              Ngày bắt đầu khoảng thời gian xét quyết định
 * @param to                Ngày kết thúc khoảng thời gian xét quyết định
 * @param items             Danh sách từng dòng quyết định ảnh hưởng đến lương
 * @param totalAdd          Tổng số tiền được cộng thêm (thưởng/phụ cấp theo quyết định)
 * @param totalDeduct       Tổng số tiền bị khấu trừ (phạt/bồi hoàn theo quyết định)
 * @param netAdjustment     Giá trị điều chỉnh ròng (totalAdd - totalDeduct)
 * @param policyVersion     Phiên bản quy tắc/chính sách tính lương được áp dụng
 * @param totalCompensation Tổng giá trị chi trả/bồi thường liên quan
 */
public record DecisionPayrollResult(Long employeeId, Long periodId, LocalDate from, LocalDate to,
        List<DecisionPayrollLine> items, BigDecimal totalAdd, BigDecimal totalDeduct,
        BigDecimal netAdjustment, String policyVersion,
        BigDecimal totalCompensation) {
}
