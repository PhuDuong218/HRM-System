package com.hrm.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Entity đại diện cho tài khoản đăng nhập hệ thống HRM, gắn với hồ sơ nhân viên và phân quyền.
 * Dùng `@Entity` để JPA quản lý và `@Table(name = "accounts")` để ánh xạ tới bảng `accounts`.
 */
@Entity
@Table(name = "accounts")
public class Account extends BaseEntity {

    // Khóa chính tự tăng của bảng tài khoản
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "account_id")
    private Long accountId;

    // Mã nhân viên sở hữu tài khoản (bắt buộc)
    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    // Quan hệ nhiều-một tới vai trò phân quyền; tải ngay (EAGER) để phục vụ kiểm tra quyền khi đăng nhập
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "role_id", nullable = false)
    private Role role;

    // Tên đăng nhập duy nhất trong hệ thống
    @Column(name = "username", nullable = false, unique = true, length = 100)
    private String username;

    // Mật khẩu đã được băm bảo mật (không lưu dạng plain text)
    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    // Trạng thái hoạt động của tài khoản (true: đang kích hoạt, false: bị khóa/vô hiệu hóa)
    @Column(name = "is_active", nullable = false)
    private boolean active;

    // Phiên bản token JWT hiện tại; dùng để vô hiệu hóa toàn bộ token cũ khi đổi mật khẩu hoặc đăng xuất
    @Column(name = "token_version", nullable = false)
    private int tokenVersion;

    public Long getAccountId() {
        return accountId;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public Role getRole() {
        return role;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public boolean isActive() {
        return active;
    }

    public int getTokenVersion() {
        return tokenVersion;
    }

    public void setEmployeeId(Long employeeId) { this.employeeId = employeeId; }
    public void setRole(Role role) { this.role = role; }
    public void setUsername(String username) { this.username = username; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public void setActive(boolean active) { this.active = active; }
    /**
     * Thu hồi toàn bộ token JWT đang hiệu lực của tài khoản bằng cách tăng `tokenVersion` lên 1.
     * Dùng `Math.addExact` để phát hiện tràn số nguyên nếu xảy ra.
     */
    public void revokeTokens() { this.tokenVersion = Math.addExact(this.tokenVersion, 1); }
}
