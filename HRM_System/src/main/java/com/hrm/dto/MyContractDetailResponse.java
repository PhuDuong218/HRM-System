package com.hrm.dto;

import com.hrm.enums.PayBasis;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * DTO (Record) trả về thông tin chi tiết một hợp đồng lao động của nhân viên đăng nhập kèm lịch sử các điều khoản lương.
 * @param contract Thông tin tổng quan hợp đồng lao động
 * @param salaryTerms Danh sách các điều khoản/mức lương áp dụng trong hợp đồng
 */
public record MyContractDetailResponse(MyContractResponse contract, List<SalaryTerm> salaryTerms) {
    /**
     * DTO (Record) lồng bên trong biểu diễn một điều khoản mức lương gắn với hợp đồng trong từng giai đoạn hiệu lực.
     * @param salaryTermId ID điều khoản lương
     * @param effectiveFrom Ngày bắt đầu áp dụng mức lương
     * @param effectiveTo Ngày kết thúc áp dụng mức lương
     * @param baseSalary Mức lương cơ bản thỏa thuận
     * @param payBasis Hình thức trả lương (theo tháng, giờ, ngày...)
     */
    public record SalaryTerm(
            Long salaryTermId, LocalDate effectiveFrom, LocalDate effectiveTo,
            BigDecimal baseSalary, PayBasis payBasis) {}
}
