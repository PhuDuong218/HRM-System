package com.hrm.repository;

import com.hrm.model.Role;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

/**
 * Repository quản lý dữ liệu vai trò phân quyền ({@link Role}) trong hệ thống RBAC.
 * Hỗ trợ kiểm tra trùng mã vai trò, khóa ghi bi quan khi cập nhật quyền quản trị và kiểm tra ràng buộc quyền.
 */
public interface RoleRepository extends JpaRepository<Role, Long> {
    /**
     * Chức năng: Kiểm tra mã vai trò đã tồn tại hay chưa (không phân biệt chữ hoa/thường).
     * Đầu vào: {@code code} - mã vai trò cần kiểm tra.
     * Kết quả: {@code true} nếu đã tồn tại vai trò trùng mã, ngược lại là {@code false}.
     */
    boolean existsByRoleCodeIgnoreCase(String code);

    /**
     * Chức năng: Tìm vai trò theo mã kèm khóa ghi bi quan để tuần tự hóa các thao tác quản trị phân quyền nhạy cảm.
     * Đầu vào / Annotation: {@code @Lock(LockModeType.PESSIMISTIC_WRITE)} khóa bản ghi ở mức DB trong transaction; {@code @Query} truy vấn JPQL theo {@code @Param("code")}.
     * Kết quả: {@link Optional} chứa {@link Role} nếu tìm thấy.
     */
    // Serialize administrative writes, including the check that the actor still has authority.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Role r where r.roleCode = :code")
    Optional<Role> findByCodeForUpdate(@Param("code") String code);

    /**
     * Chức năng: Kiểm tra một quyền (permission) cụ thể có đang được gán cho bất kỳ vai trò nào hay không trước khi xóa.
     * Đầu vào / Annotation: {@code @Query} đếm số vai trò có liên kết tới quyền mang {@code @Param("id")}.
     * Kết quả: {@code true} nếu quyền đang được sử dụng, {@code false} nếu chưa gán cho vai trò nào.
     */
    @Query("select count(r) > 0 from Role r join r.permissions p where p.permissionId = :id")
    boolean usesPermission(@Param("id") Long id);
}
