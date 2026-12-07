package com.hrm.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * DTO (Java Record) đánh giá điều kiện sẵn sàng trước khi phê duyệt đơn xin nghỉ việc của nhân viên.
 * Cho biết đơn có thể duyệt ngay hay không (canApprove), thông báo kết quả và danh sách các vướng mắc cần xử lý.
 */
public record ResignationReadinessDTO(long requestId,long employeeId,String employeeCode,String employeeName,
        LocalDate lastWorkingDate,boolean canApprove,String approvalMessage,List<Issue> issues) {
    /**
     * Record lồng nhau biểu diễn từng bản ghi cụ thể đang vướng mắc (ví dụ: đơn phép, tài sản hoặc công việc chưa bàn giao).
     */
    public record Record(long id,String label,String from,String to) {}
    /**
     * Record lồng nhau mô tả một nhóm vấn đề cản trở duyệt nghỉ việc kèm số lượng, hướng dẫn xử lý và đường dẫn điều hướng UI.
     */
    public record Issue(String code,String title,long count,String instruction,String route,List<Record> records) {}
}
