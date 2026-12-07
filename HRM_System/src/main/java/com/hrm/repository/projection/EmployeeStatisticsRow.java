package com.hrm.repository.projection;

/**
 * Interface Projection dùng để ánh xạ kết quả thống kê số lượng nhân sự theo từng nhóm (phòng ban, chức vụ, trạng thái...).
 * Hỗ trợ hiển thị biểu đồ phân bổ nhân sự trên báo cáo và dashboard HRM.
 */
public interface EmployeeStatisticsRow {

    /**
     * Chức năng: Lấy ID của nhóm phân loại nhân sự (ví dụ: ID phòng ban hoặc chức danh).
     * Kết quả: ID nhóm ({@link Long}).
     */
    Long getGroupId();

    /**
     * Chức năng: Lấy mã định danh của nhóm thống kê.
     * Kết quả: Chuỗi mã nhóm.
     */
    String getGroupCode();

    /**
     * Chức năng: Lấy tên hiển thị của nhóm thống kê.
     * Kết quả: Tên nhóm nhân sự.
     */
    String getGroupName();

    /**
     * Chức năng: Lấy tổng số lượng nhân viên thuộc nhóm này.
     * Kết quả: Số lượng nhân viên ({@link Long}).
     */
    Long getEmployeeCount();
}
