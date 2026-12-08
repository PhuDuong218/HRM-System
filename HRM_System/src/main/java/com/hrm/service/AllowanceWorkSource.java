package com.hrm.service;
import com.hrm.dto.AllowanceWorkData;
import java.time.LocalDate;
/**
 * Interface nguồn dữ liệu công hợp lệ để tính phụ cấp theo ngày công hoặc giờ công.
 * Tách riêng hợp đồng đọc dữ liệu chấm công nhằm dễ thay thế nguồn công khi tính phụ cấp.
 */
public interface AllowanceWorkSource {
    /**
     * Chức năng: Tải dữ liệu ngày công/giờ công hợp lệ của một nhân viên trong khoảng thời gian chỉ định.
     * Đầu vào: employeeId (ID nhân viên), from (từ ngày), to (đến ngày).
     * Xử lý & Kết quả: Trả về đối tượng AllowanceWorkData chứa danh sách ngày công và thông tin đối chiếu.
     */
    AllowanceWorkData load(Long employeeId,LocalDate from,LocalDate to);
}