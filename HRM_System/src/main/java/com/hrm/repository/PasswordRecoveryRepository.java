package com.hrm.repository;

import com.hrm.model.PasswordRecovery;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository JPA quản lý các yêu cầu khôi phục/đặt lại mật khẩu ({@link PasswordRecovery}).
 * Kế thừa {@link JpaRepository} để cung cấp đầy đủ các thao tác lưu trữ và truy vấn chuẩn trên bảng khôi phục mật khẩu.
 */
public interface PasswordRecoveryRepository extends JpaRepository<PasswordRecovery, Long> {}
