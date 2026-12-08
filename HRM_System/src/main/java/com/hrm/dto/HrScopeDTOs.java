package com.hrm.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.Set;

/** All input times are UTC; effective interval is [from, to). */
/**
 * Lớp tổng hợp (container class) chứa các DTO quản lý phạm vi phụ trách phòng ban của tài khoản HR (HR Scope):
 * cấp quyền, cập nhật thời hạn hiệu lực, thu hồi quyền, thay thế đồng loạt danh sách phòng ban và hiển thị trạng thái phạm vi.
 */
public final class HrScopeDTOs {
    // Ngăn khởi tạo thể hiện vì lớp chỉ chứa các Record DTO tĩnh
    private HrScopeDTOs() {
    }

    /**
     * Yêu cầu cấp quyền phụ trách một phòng ban cho tài khoản HR trong khoảng thời gian [effectiveFrom, effectiveTo) (tính theo UTC) kèm lý do.
     */
    public record GrantRequest(
            @NotNull @Positive Long hrAccountId,
            @NotNull @Positive Long departmentId,
            @NotNull LocalDateTime effectiveFrom,
            LocalDateTime effectiveTo,
            @NotBlank @Size(max = 1000) String reason) {
    }

    /**
     * Yêu cầu điều chỉnh khoảng thời gian hiệu lực của một bản ghi phạm vi HR đã cấp trước đó.
     */
    public record UpdateRequest(
            @NotNull LocalDateTime effectiveFrom,
            LocalDateTime effectiveTo,
            @NotBlank @Size(max = 1000) String reason) {
    }

    /**
     * Yêu cầu thu hồi quyền phụ trách phòng ban của HR, bắt buộc nêu rõ lý do (@NotBlank).
     */
    public record RevokeRequest(@NotBlank @Size(max = 1000) String reason) {
    }

    /**
     * Yêu cầu thay thế toàn bộ danh sách phòng ban phụ trách của HR; dùng expectedDepartmentIds để kiểm tra xung đột dữ liệu trước khi ghi đè.
     */
    public record ReplaceDepartmentsRequest(
            @NotNull Set<@NotNull @Positive Long> expectedDepartmentIds,
            @NotNull @Size(min = 1) Set<@NotNull @Positive Long> departmentIds,
            @NotBlank @Size(max = 1000) String reason) {}

    /**
     * Dữ liệu chi tiết một bản ghi phân quyền phạm vi HR trả về cho client (bao gồm cả thông tin thu hồi và audit tạo/cập nhật).
     */
    public record ScopeView(long scopeId, long hrAccountId, long departmentId,
            LocalDateTime effectiveFrom, LocalDateTime effectiveTo,
            LocalDateTime revokedAt, Long revokedBy,
            LocalDateTime createdAt, long createdBy,
            LocalDateTime updatedAt, Long updatedBy) {
    }

    /**
     * Thông tin tóm tắt phòng ban đang có hiệu lực phụ trách của tài khoản HR.
     */
    public record ActiveDepartment(long departmentId, String departmentName) {}
    /**
     * Tùy chọn phòng ban hiển thị trên giao diện phân quyền HR (kèm trạng thái hoạt động của phòng ban và cờ đã được gán hay chưa).
     */
    public record DepartmentOption(long departmentId, String departmentName, boolean active, boolean assigned) {}
}
