package com.hrm.repository;

import com.hrm.model.Permission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Set;

/**
 * Repository quản lý dữ liệu quyền hạn ({@link Permission}) phục vụ phân quyền RBAC trong hệ thống HRM.
 * Kế thừa {@link JpaRepository} để thao tác với bảng {@code permissions}.
 */
public interface PermissionRepository extends JpaRepository<Permission, Long> {

    /**
     * Chức năng: Kiểm tra mã quyền (permission code) đã tồn tại trong hệ thống hay chưa, không phân biệt hoa thường.
     * Đầu vào: {@code code} là chuỗi mã quyền cần kiểm tra.
     * Xử lý & Kết quả: Spring Data JPA tự động sinh câu truy vấn kiểm tra tồn tại và trả về {@code boolean}.
     */
    boolean existsByPermissionCodeIgnoreCase(String code);

    /**
     * Chức năng: Lấy tập hợp tất cả mã quyền được gán cho một vai trò (Role) cụ thể.
     * Đầu vào / Annotation: {@code @Query(nativeQuery = true)} join bảng {@code permissions} và {@code role_permissions}; {@code @Param("roleId")} là ID vai trò.
     * Xử lý & Kết quả: Truy vấn danh sách {@code permission_code} theo vai trò và trả về {@link Set} các chuỗi mã quyền không trùng lặp.
     */
    @Query(value = """
            select p.permission_code
            from permissions p
            join role_permissions rp on rp.permission_id = p.permission_id
            where rp.role_id = :roleId
            """, nativeQuery = true)
    Set<String> findCodesByRoleId(@Param("roleId") Long roleId);
}
