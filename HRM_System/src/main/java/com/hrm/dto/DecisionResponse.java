package com.hrm.dto;

import java.math.BigDecimal;
import java.time.*;
import com.hrm.enums.*;

/**
 * DTO (Java record) trả về thông tin đầy đủ của một quyết định khen thưởng hoặc kỷ luật.
 *
 * @param decisionId                ID định danh quyết định
 * @param employeeId                ID nhân viên liên quan
 * @param decisionNumber            Số hiệu quyết định
 * @param decisionType              Loại quyết định
 * @param content                   Nội dung chi tiết quyết định
 * @param issuedDate                Ngày ban hành quyết định
 * @param issuedBy                  ID tài khoản người lập/ban hành quyết định
 * @param approvalStatus            Trạng thái phê duyệt hiện tại (chờ duyệt, đã duyệt, từ chối...)
 * @param approvedBy                ID tài khoản người phê duyệt
 * @param approvedAt                Thời điểm phê duyệt
 * @param payrollEffect             Chiều tác động vào lương (cộng, trừ, không ảnh hưởng)
 * @param amount                    Số tiền thưởng/phạt kèm theo
 * @param applyDate                 Ngày hiệu lực áp dụng vào bảng lương
 * @param disciplineForm            Hình thức kỷ luật (nếu là quyết định kỷ luật)
 * @param violationDate             Ngày xảy ra vi phạm
 * @param salaryIncreaseDelayMonths Số tháng kéo dài thời hạn nâng lương
 * @param reviewBlocker             Thông báo lý do chặn duyệt (nếu quyết định vướng điều kiện không thể phê duyệt)
 */
public record DecisionResponse(Long decisionId, Long employeeId, String decisionNumber,
        DecisionType decisionType, String content, LocalDate issuedDate, Long issuedBy,
        DecisionApprovalStatus approvalStatus, Long approvedBy, LocalDateTime approvedAt,
        DecisionPayrollEffect payrollEffect, BigDecimal amount, LocalDate applyDate,
        DisciplineForm disciplineForm, LocalDate violationDate, Integer salaryIncreaseDelayMonths,String reviewBlocker) {
    /**
     * Constructor rút gọn cho trường hợp không có thông tin chặn duyệt ({@code reviewBlocker = null}).
     */
    public DecisionResponse(Long decisionId,Long employeeId,String decisionNumber,DecisionType decisionType,String content,LocalDate issuedDate,Long issuedBy,DecisionApprovalStatus approvalStatus,Long approvedBy,LocalDateTime approvedAt,DecisionPayrollEffect payrollEffect,BigDecimal amount,LocalDate applyDate,DisciplineForm disciplineForm,LocalDate violationDate,Integer salaryIncreaseDelayMonths){
        this(decisionId,employeeId,decisionNumber,decisionType,content,issuedDate,issuedBy,approvalStatus,approvedBy,approvedAt,payrollEffect,amount,applyDate,disciplineForm,violationDate,salaryIncreaseDelayMonths,null);
    }
}
