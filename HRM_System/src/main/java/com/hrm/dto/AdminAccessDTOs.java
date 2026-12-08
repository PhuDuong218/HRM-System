package com.hrm.dto;

import com.hrm.enums.EmploymentStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * Lớp gom nhóm (container) các DTO dạng record phục vụ phân hệ quản trị tài khoản và phân quyền (RBAC) của Admin.
 * Khai báo final và constructor private để chỉ dùng như namespace chứa các DTO đầu vào/đầu ra.
 */
public final class AdminAccessDTOs {
    /** Constructor private ngăn khởi tạo đối tượng từ lớp gom nhóm tiện ích này. */
    private AdminAccessDTOs() {}

    /**
     * DTO đầu vào khi tạo tài khoản đăng nhập mới cho nhân viên.
     * Kiểm tra hợp lệ: @NotNull/@Positive cho employeeId, roleId; @Pattern giới hạn định dạng username; mật khẩu 8-72 ký tự.
     */
    public record CreateAccount(
            @NotNull @Positive Long employeeId,
            @NotNull @Positive Long roleId,
            @NotBlank @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._@-]*") String username,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank String confirmPassword,
            @NotNull Boolean active) {}

    /**
     * DTO đầu vào khi cập nhật thông tin cơ bản của tài khoản (vai trò, tên đăng nhập, trạng thái hoạt động).
     * Không cho phép đổi nhân viên sở hữu hoặc mật khẩu qua endpoint này.
     */
    // Employee ownership is immutable; password changes use the existing password endpoints.
    public record UpdateAccount(
            @NotNull @Positive Long roleId,
            @NotBlank @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._@-]*") String username,
            @NotNull Boolean active) {}

    /**
     * DTO đổi trạng thái kích hoạt tài khoản có kiểm tra xung đột (expectedActive so với trạng thái hiện tại).
     */
    public record ChangeAccountStatus(@NotNull Boolean expectedActive, @NotNull Boolean active) {}

    /**
     * DTO cập nhật đồng bộ định danh tài khoản: username, vai trò, phòng ban phụ trách và thay đổi trưởng phòng (nếu có).
     * Các trường expected* giúp phát hiện xung đột dữ liệu khi nhiều admin thao tác đồng thời; @Valid kiểm tra lồng AccountHeadChange.
     */
    public record EditAccountIdentity(
            @NotBlank @Size(max = 100) String expectedUsername,
            @NotNull @Positive Long expectedRoleId,
            @NotBlank @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._@-]*") String username,
            @NotNull @Positive Long roleId,
            Set<@NotNull @Positive Long> expectedDepartmentIds,
            Set<@NotNull @Positive Long> departmentIds,
            @Valid AccountHeadChange headChange) {
        /**
         * Chức năng: Constructor rút gọn khi chỉnh sửa tài khoản mà không kèm thay đổi chức vụ trưởng phòng.
         * Xử lý & Kết quả: Ủy quyền sang constructor chính với headChange = null.
         */
        public EditAccountIdentity(String expectedUsername, Long expectedRoleId, String username, Long roleId,
                Set<Long> expectedDepartmentIds, Set<Long> departmentIds) {
            this(expectedUsername, expectedRoleId, username, roleId, expectedDepartmentIds, departmentIds, null);
        }
    }

    /**
     * DTO mô tả yêu cầu bổ nhiệm hoặc miễn nhiệm vị trí trưởng phòng ban gắn với tài khoản.
     * Gồm cờ bổ nhiệm (appoint), ngày hiệu lực, chức vụ kế tiếp (nếu có) và lý do bắt buộc.
     */
    public record AccountHeadChange(@NotNull Boolean appoint, @NotNull LocalDate effectiveFrom,
            @Positive Long nextPositionId, @NotBlank @Size(max = 1000) String reason) {}

    /**
     * DTO đầu ra hiển thị thông tin tổng hợp của tài khoản trên màn hình quản trị.
     * Bao gồm thông tin nhân viên, vai trò, trạng thái làm việc và cờ trưởng phòng (departmentHead).
     */
    public record AccountView(Long accountId, Long employeeId, String employeeCode, String fullName,
            Long roleId, String roleCode, String roleName, String username, boolean active,
            LocalDateTime createdAt, LocalDateTime updatedAt, EmploymentStatus employmentStatus, boolean departmentHead) {
        /**
         * Chức năng: Constructor tương thích ngược khi chưa truyền cờ trưởng phòng.
         * Xử lý & Kết quả: Gọi constructor chính với departmentHead mặc định là false.
         */
        public AccountView(Long accountId, Long employeeId, String employeeCode, String fullName, Long roleId, String roleCode, String roleName, String username, boolean active, LocalDateTime createdAt, LocalDateTime updatedAt, EmploymentStatus employmentStatus){this(accountId,employeeId,employeeCode,fullName,roleId,roleCode,roleName,username,active,createdAt,updatedAt,employmentStatus,false);}
    }

    /** DTO đầu ra chứa thông tin liên hệ (email, số điện thoại) của tài khoản nhân viên. */
    public record AccountContact(String email, String phone) {}

    /** DTO đầu ra biểu diễn nhân viên đủ điều kiện được cấp tài khoản đăng nhập mới. */
    public record EligibleEmployee(Long employeeId, String employeeCode, String fullName) {}

    /** DTO đầu ra thông tin vai trò kèm danh sách các quyền (PermissionView) được gán. */
    public record RoleView(Long roleId, String roleCode, String roleName, List<PermissionView> permissions) {}

    /** DTO đầu vào cập nhật tên hiển thị và mô tả của một quyền hạn (Permission). */
    public record UpdatePermission(@NotBlank @Size(max = 200) String permissionName,
            @Size(max = 1000) String description) {}
    /** DTO đầu vào sửa thông tin quyền hạn có kiểm tra dữ liệu kỳ vọng (expectedName, expectedDescription) chống ghi đè. */
    public record EditPermissionDetails(@NotBlank @Size(max = 200) String expectedName,
            @Size(max = 1000) String expectedDescription,
            @NotBlank @Size(max = 200) String permissionName,
            @Size(max = 1000) String description) {}
    /** DTO đầu ra biểu diễn chi tiết một quyền hạn trong hệ thống phân quyền. */
    public record PermissionView(Long permissionId, String permissionCode, String permissionName, String description) {}
}
