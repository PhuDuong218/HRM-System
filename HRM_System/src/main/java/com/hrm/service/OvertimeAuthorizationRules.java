package com.hrm.service;

/**
 * Pure, independently testable authorization decisions.
 * Matrix (confirmed with the business owner):
 * - EMPLOYEE: may only submit own OT and view own OT; never
 * approves/records/confirms.
 * - HR: may view OT in its department scope, including other HR; handles only
 * EMPLOYEE OT and never handles its own OT.
 * - ADMIN: administrator only, does not clock in or register OT.
 * - ADMIN: may manage EMPLOYEE/HR requests globally, including both approval
 * and confirmation.
 * - All state transitions must be audited.
 */
/**
 * Lớp quy tắc phân quyền thuần (không phụ thuộc CSDL, dễ kiểm thử đơn vị) cho quy trình tăng ca (OT).
 * Quy định rõ phạm vi xử lý giữa EMPLOYEE (chỉ nộp/xem đơn của mình), HR (xử lý đơn EMPLOYEE trong phòng ban, không tự duyệt cho mình) và ADMIN (quản trị toàn hệ thống, không tự đăng ký OT).
 */
public final class OvertimeAuthorizationRules {
    /**
     * Constructor private ngăn khởi tạo đối tượng từ lớp quy tắc tĩnh.
     */
    private OvertimeAuthorizationRules() {
    }

    /**
     * Chức năng: Kiểm tra vai trò có được phép đăng ký làm thêm giờ (OT) hay không.
     * Kết quả: Chỉ EMPLOYEE và HR được phép đăng ký; ADMIN không chấm công hay đăng ký OT.
     */
    public static boolean canRegister(String actorRole) {
        return "EMPLOYEE".equals(actorRole) || "HR".equals(actorRole);
    }

    /**
     * Chức năng: Kiểm tra vai trò của người nộp đơn OT có hợp lệ theo nghiệp vụ hay không.
     */
    public static boolean isEligibleApplicant(String applicantRole) {
        return canRegister(applicantRole);
    }

    /**
     * Chức năng: Kiểm tra người thực hiện thao tác có trùng với nhân viên nộp đơn hay không.
     */
    private static boolean isSelf(Long actorEmployeeId, long applicantEmployeeId) {
        return actorEmployeeId != null && actorEmployeeId == applicantEmployeeId;
    }

    /**
     * Chức năng: Kiểm tra quyền duyệt đơn đăng ký OT.
     * Xử lý & Kết quả: ADMIN duyệt được toàn hệ thống; HR chỉ duyệt đơn của EMPLOYEE thuộc phạm vi phòng ban mình quản lý và không tự duyệt cho chính mình.
     */
    public static boolean canApprove(String actorRole, String applicantRole,
            Long actorEmployeeId, long applicantEmployeeId, boolean withinHrScope) {
        if (!isEligibleApplicant(applicantRole))
            return false;
        if ("ADMIN".equals(actorRole))
            return true;
        // Chặn người duyệt tự duyệt đơn OT của chính mình
        if (isSelf(actorEmployeeId, applicantEmployeeId))
            return false;
        return "HR".equals(actorRole) && "EMPLOYEE".equals(applicantRole)
                && actorEmployeeId != null && withinHrScope;
    }

    /**
     * Recording actual time and resolving overflow follow the same rule as
     * approval.
     */
    /**
     * Chức năng: Kiểm tra quyền ghi nhận giờ OT thực tế và xử lý phần vượt trần (áp dụng cùng quy tắc như duyệt đơn).
     */
    public static boolean canRecordActual(String actorRole, String applicantRole,
            Long actorEmployeeId, long applicantEmployeeId, boolean withinHrScope) {
        return canApprove(actorRole, applicantRole, actorEmployeeId, applicantEmployeeId, withinHrScope);
    }

    /**
     * Chức năng: Kiểm tra quyền xác nhận giờ OT thực tế để chốt tính lương.
     * Xử lý & Kết quả: Tương tự quyền duyệt nhưng bắt buộc tách biệt trách nhiệm (người xác nhận actorAccountId phải khác người đã duyệt approvedByAccountId).
     */
    public static boolean canConfirm(String actorRole, String applicantRole,
            Long actorEmployeeId, long applicantEmployeeId,
            long approvedByAccountId, long actorAccountId, boolean withinHrScope) {
        if (!isEligibleApplicant(applicantRole))
            return false;
        // Đảm bảo nguyên tắc kiểm soát chéo: người xác nhận không được trùng với người đã duyệt đơn
        if ("ADMIN".equals(actorRole))
            return actorAccountId != approvedByAccountId;
        if (isSelf(actorEmployeeId, applicantEmployeeId))
            return false;
        return "HR".equals(actorRole) && "EMPLOYEE".equals(applicantRole)
                && actorEmployeeId != null && actorAccountId != approvedByAccountId && withinHrScope;
    }

    /**
     * Chức năng: Kiểm tra quyền xem chi tiết đơn tăng ca.
     * Kết quả: Chính chủ được xem đơn của mình; ADMIN xem tất cả; HR xem được đơn trong phạm vi phòng ban (bao gồm đơn của HR khác).
     */
    public static boolean canView(String actorRole, String applicantRole,
            Long actorEmployeeId, long applicantEmployeeId, boolean withinHrScope) {
        if (isSelf(actorEmployeeId, applicantEmployeeId) && canRegister(actorRole))
            return true;
        if ("ADMIN".equals(actorRole))
            return true;
        return "HR".equals(actorRole) && withinHrScope;
    }
}
