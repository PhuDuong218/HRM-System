package com.hrm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.hrm.model.LeaveType;

/**
 * Repository JPA quản lý danh mục loại nghỉ phép ({@link LeaveType}, như phép năm, nghỉ ốm, nghỉ không lương).
 * Kế thừa {@link JpaRepository} cho các thao tác CRUD cơ bản; {@code @Repository} đánh dấu bean tầng truy xuất dữ liệu.
 */
@Repository
public interface LeaveTypeRepository
        extends JpaRepository<LeaveType, Long> {

    /**
     * Chức năng: Kiểm tra mã loại nghỉ phép ({@code typeCode}) đã tồn tại trong hệ thống hay chưa để tránh trùng mã khi tạo mới.
     * Đầu vào: {@code typeCode} là mã loại nghỉ phép cần kiểm tra.
     * Xử lý & Kết quả: Spring Data JPA tự sinh truy vấn từ tên hàm, trả về {@code boolean}.
     */
    boolean existsByTypeCode(String typeCode);
}