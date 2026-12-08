package com.hrm.repository;

import java.util.Optional;
import com.hrm.model.AllowanceType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

/**
 * Repository quản lý danh mục loại phụ cấp ({@link AllowanceType}),
 * kế thừa các thao tác CRUD chuẩn từ {@link JpaRepository}.
 */
public interface AllowanceTypeRepository extends JpaRepository<AllowanceType,Long> {
    /**
     * Chức năng: Kiểm tra mã loại phụ cấp đã tồn tại trong hệ thống hay chưa.
     * Đầu vào: {@code code} - mã loại phụ cấp.
     * Kết quả: {@code true} nếu mã đã tồn tại, ngược lại {@code false}.
     */
    boolean existsByTypeCode(String code);

    /**
     * Chức năng: Lấy loại phụ cấp theo ID kèm khóa ghi bi quan để cập nhật an toàn.
     * Đầu vào: {@code @Lock(LockModeType.PESSIMISTIC_WRITE)} và {@code @Query} lọc theo {@code id}.
     * Kết quả: {@link Optional} chứa {@link AllowanceType} nếu tìm thấy.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from AllowanceType t where t.allowanceTypeId=:id")
    Optional<AllowanceType> findByIdForUpdate(@Param("id") Long id);
}