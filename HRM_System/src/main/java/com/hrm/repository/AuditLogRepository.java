package com.hrm.repository;

import com.hrm.model.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository lưu trữ và truy vấn nhật ký kiểm toán hệ thống ({@link AuditLog}),
 * kế thừa toàn bộ thao tác CRUD và phân trang chuẩn từ {@link JpaRepository}.
 */
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
}
