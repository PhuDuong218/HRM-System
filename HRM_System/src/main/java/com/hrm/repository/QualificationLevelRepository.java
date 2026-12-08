package com.hrm.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.hrm.model.QualificationLevel;

/**
 * Repository thao tác với bảng danh mục trình độ/bậc chuyên môn ({@link QualificationLevel}).
 * Kế thừa {@link JpaRepository} để cung cấp sẵn các thao tác CRUD cơ bản và truy vấn tùy chỉnh.
 */
public interface QualificationLevelRepository extends JpaRepository<QualificationLevel, Long> {
    /**
     * Chức năng: Kiểm tra mã bậc trình độ đã tồn tại trong hệ thống hay chưa (tránh trùng mã khi tạo/cập nhật).
     * Đầu vào: {@code levelCode} - mã trình độ chuyên môn cần kiểm tra.
     * Kết quả: {@code true} nếu mã đã tồn tại, {@code false} nếu chưa có.
     */
    boolean existsByLevelCode(String levelCode);
}
