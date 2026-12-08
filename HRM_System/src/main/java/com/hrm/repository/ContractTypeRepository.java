package com.hrm.repository;

import com.hrm.model.ContractType;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository quản lý danh mục loại hợp đồng lao động ({@link ContractType}),
 * kế thừa các thao tác CRUD chuẩn từ {@link JpaRepository}.
 */
public interface ContractTypeRepository extends JpaRepository<ContractType, Long> {
    /**
     * Chức năng: Kiểm tra mã loại hợp đồng đã tồn tại hay chưa để tránh trùng lặp.
     * Đầu vào: {@code typeCode} - mã loại hợp đồng cần kiểm tra.
     * Kết quả: {@code true} nếu mã đã tồn tại, ngược lại {@code false}.
     */
    boolean existsByTypeCode(String typeCode);
}