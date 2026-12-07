package com.hrm.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;

/**
 * Entity đại diện cho một quyền hạn (Permission) trong hệ thống phân quyền RBAC của HRM.
 * {@code @Entity} đánh dấu lớp ánh xạ với CSDL, {@code @Table(name = "permissions")} chỉ định bảng lưu trữ.
 */
@Entity
@Table(name = "permissions")
public class Permission {

    /** Khóa chính tự tăng định danh bản ghi quyền hạn. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "permission_id")
    private Long permissionId;

    /** Mã quyền duy nhất (ví dụ: EMPLOYEE_READ), dùng để kiểm tra phân quyền trên API. */
    @Column(name = "permission_code", nullable = false, length = 100)
    private String permissionCode;

    /** Tên hiển thị của quyền hạn trên giao diện quản trị. */
    @Column(name = "permission_name", nullable = false, length = 200)
    private String permissionName;

    /** Mô tả chi tiết phạm vi và tác dụng của quyền hạn. */
    @Column(name = "description", length = 1000)
    private String description;

    public Long getPermissionId() {
        return permissionId;
    }

    public String getPermissionCode() {
        return permissionCode;
    }

    public String getPermissionName() { return permissionName; }
    public String getDescription() { return description; }
    public void setPermissionCode(String permissionCode) { this.permissionCode = permissionCode; }
    public void setPermissionName(String permissionName) { this.permissionName = permissionName; }
    public void setDescription(String description) { this.description = description; }
}
