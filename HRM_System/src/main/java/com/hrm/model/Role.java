package com.hrm.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.JoinTable;
import jakarta.persistence.JoinColumn;
import java.util.HashSet;
import java.util.Set;

/**
 * Entity đại diện cho vai trò (Role) trong mô hình phân quyền RBAC của hệ thống HRM.
 * Sử dụng @Entity và @Table(name = "roles") ánh xạ tới bảng vai trò người dùng.
 */
@Entity
@Table(name = "roles")
public class Role {

    /** Khóa chính tự tăng định danh vai trò. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "role_id")
    private Long roleId;

    /** Mã vai trò dùng trong kiểm tra phân quyền (ví dụ: ADMIN, HR, EMPLOYEE). */
    @Column(name = "role_code", nullable = false, length = 50)
    private String roleCode;

    /** Tên hiển thị của vai trò trên giao diện quản trị. */
    @Column(name = "role_name", nullable = false, length = 100)
    private String roleName;

    /** Tập hợp các quyền hạn gắn với vai trò (@ManyToMany liên kết qua bảng trung gian role_permissions). */
    @ManyToMany
    @JoinTable(name = "role_permissions", joinColumns = @JoinColumn(name = "role_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> permissions = new HashSet<>();

    public Long getRoleId() {
        return roleId;
    }

    public String getRoleCode() {
        return roleCode;
    }

    public String getRoleName() { return roleName; }
    public Set<Permission> getPermissions() { return permissions; }
    public void setRoleCode(String roleCode) { this.roleCode = roleCode; }
    public void setRoleName(String roleName) { this.roleName = roleName; }
    public void setPermissions(Set<Permission> permissions) { this.permissions = new HashSet<>(permissions); }
}
