package com.hrm.service;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Read-only admission and approval preflight rules for attendance correction
 * requests.
 * This intentionally performs NO INSERT/UPDATE and never treats an
 * employee_requests
 * record of another request_type as an attendance request.
 *
 * Service callers MUST load authoritative values from the database, enforce
 * RBAC,
 * protect a complete approval with a transaction/locks, and re-check all rules
 * under those locks; passing preflight alone DOES NOT authorize persistence.
 */
/**
 * Lớp quy tắc kiểm tra điều kiện trước (preflight, chỉ đọc) cho yêu cầu chỉnh sửa/bổ sung chấm công.
 * Không thực hiện INSERT/UPDATE xuống DB; service gọi phải tự kiểm tra RBAC, khóa bản ghi trong transaction và đối chiếu lại quy tắc.
 */
public final class AttendanceCorrectionPreflight {
    /**
     * Hàm khởi tạo private để ngăn việc tạo instance cho lớp tiện ích chỉ chứa hàm tĩnh.
     */
    private AttendanceCorrectionPreflight() {
    }

    /**
     * Record lưu ảnh chụp trạng thái bản ghi chấm công hiện tại (giờ vào/ra, đã xác nhận chưa và version).
     */
    public record ExistingAttendance(LocalDateTime actualIn, LocalDateTime actualOut,
            boolean confirmed, long version) {
    }

    /**
     * Record biểu diễn đề xuất chỉnh sửa công do người dùng gửi lên (giờ vào/ra đề xuất và lý do).
     */
    public record Proposal(boolean changeIn, LocalDateTime proposedIn,
            boolean changeOut, LocalDateTime proposedOut,
            String reason) {
    }

    /**
     * Record biểu diễn một khoảng thời gian chấm công hợp lệ khác dùng để kiểm tra trùng giờ.
     */
    public record AttendanceWindow(LocalDateTime start, LocalDateTime end) {
    }

    /**
     * Danh sách mã kết quả / lý do từ chối khi kiểm tra điều kiện sửa công:
     * - NONE: Hợp lệ, cho phép tiếp tục xử lý.
     * - INVALID_PROPOSAL: Đề xuất không hợp lệ (không đổi giờ hoặc thiếu lý do/giờ không khớp).
     * - NO_SCHEDULE: Không có lịch làm việc hợp lệ.
     * - OUTSIDE_SUBMISSION_DEADLINE: Đã quá hạn nộp yêu cầu sửa công.
     * - ACTIVE_REQUEST_EXISTS: Đã có đơn sửa công đang chờ duyệt cho ca này.
     * - PENDING_UNCONFIRM: Bản ghi công đã xác nhận, không thể đi theo luồng chưa xác nhận.
     * - ORIGINAL_CHANGED: Dữ liệu công gốc đã thay đổi so với lúc gửi đơn.
     * - INVALID_INTERVAL: Khoảng giờ vào/ra hiệu lực sau khi áp dụng đề xuất không hợp lệ.
     * - TIME_OVERLAP: Giờ công đề xuất bị chồng chéo với bản ghi công hợp lệ khác.
     * - PAYROLL_OR_PERIOD_LOCKED: Kỳ chấm công hoặc bảng lương đã bị khóa.
     */
    public enum Rejection {
        NONE, INVALID_PROPOSAL, NO_SCHEDULE, OUTSIDE_SUBMISSION_DEADLINE,
        ACTIVE_REQUEST_EXISTS, PENDING_UNCONFIRM, ORIGINAL_CHANGED,
        INVALID_INTERVAL, TIME_OVERLAP, PAYROLL_OR_PERIOD_LOCKED
    }

    /**
     * Record kết quả kiểm tra preflight gồm mã lý do (Rejection) và cặp giờ vào/ra hiệu lực sau khi áp dụng đề xuất.
     */
    public record Decision(Rejection reason, LocalDateTime effectiveIn,
            LocalDateTime effectiveOut) {
        /**
         * Chức năng: Kiểm tra kết quả preflight có được phép hay không (true nếu reason == Rejection.NONE).
         */
        public boolean allowed() {
            return reason == Rejection.NONE;
        }
    }

    /**
     * Chức năng: Chạy tuần tự toàn bộ các quy tắc kiểm tra điều kiện trước cho một đề xuất sửa công.
     * Đầu vào: Thông tin lịch ca, thời điểm nộp, cờ có đơn đang chờ, bản ghi hiện tại vs snapshot lúc nộp, đề xuất sửa, các khoảng công khác và cờ khóa kỳ lương.
     * Xử lý & Kết quả: Kiểm tra hạn nộp, kỳ lương, xung đột phiên bản và chồng chéo khung giờ; trả về Decision với Rejection.NONE hoặc mã từ chối tương ứng.
     */
    public static Decision preflight(
            boolean validSchedule, LocalDateTime shiftStart,
            LocalDateTime submittedAt, boolean activeRequestForShift,
            ExistingAttendance current, ExistingAttendance submittedSnapshot,
            Proposal proposal, Iterable<AttendanceWindow> otherValidAttendance,
            boolean periodOrPayrollLocked) {
        Objects.requireNonNull(submittedAt, "submittedAt");
        if (!validSchedule || shiftStart == null)
            return deny(Rejection.NO_SCHEDULE);
        // Kiểm tra thời điểm nộp đơn vẫn nằm trong hạn chót quy định của ngày ca làm việc.
        if (!AttendanceRequestRules.within(submittedAt,
                AttendanceRequestRules.submissionDeadline(shiftStart.toLocalDate()))) {
            return deny(Rejection.OUTSIDE_SUBMISSION_DEADLINE);
        }
        if (activeRequestForShift)
            return deny(Rejection.ACTIVE_REQUEST_EXISTS);
        if (!proposalValid(proposal))
            return deny(Rejection.INVALID_PROPOSAL);
        if (periodOrPayrollLocked)
            return deny(Rejection.PAYROLL_OR_PERIOD_LOCKED);
        if (current != null && current.confirmed())
            return deny(Rejection.PENDING_UNCONFIRM);
        // Phát hiện dữ liệu gốc bị thay đổi đồng thời kể từ thời điểm mở form/tạo snapshot.
        if (!sameSnapshot(current, submittedSnapshot))
            return deny(Rejection.ORIGINAL_CHANGED);

        LocalDateTime effectiveIn = proposal.changeIn() ? proposal.proposedIn()
                : current == null ? null : current.actualIn();
        LocalDateTime effectiveOut = proposal.changeOut() ? proposal.proposedOut()
                : current == null ? null : current.actualOut();
        // Có giờ ra nhưng thiếu giờ vào hoặc giờ ra không sau giờ vào thì không hợp lệ.
        if (effectiveOut != null && (effectiveIn == null || !effectiveOut.isAfter(effectiveIn))) {
            return deny(Rejection.INVALID_INTERVAL);
        }
        // Kiểm tra khung giờ hiệu lực mới không bị trùng lấn với bất kỳ bản ghi công hợp lệ nào khác.
        if (effectiveIn != null && effectiveOut != null && otherValidAttendance != null) {
            for (AttendanceWindow other : otherValidAttendance) {
                if (other == null || other.start() == null || other.end() == null)
                    continue;
                if (effectiveIn.isBefore(other.end()) && other.start().isBefore(effectiveOut)) {
                    return deny(Rejection.TIME_OVERLAP);
                }
            }
        }
        return new Decision(Rejection.NONE, effectiveIn, effectiveOut);
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ cơ bản của đề xuất sửa công (phải đổi ít nhất giờ vào hoặc ra, có lý do và giờ ra sau giờ vào nếu sửa cả hai).
     */
    private static boolean proposalValid(Proposal p) {
        if (p == null || (!p.changeIn() && !p.changeOut()) ||
                p.reason() == null || p.reason().isBlank())
            return false;
        if (p.changeIn() && p.proposedIn() == null)
            return false;
        if (p.changeOut() && p.proposedOut() == null)
            return false;
        return !p.changeIn() || !p.changeOut() || p.proposedOut().isAfter(p.proposedIn());
    }

    /**
     * Chức năng: So sánh hai ảnh chụp bản ghi chấm công (hiện tại và lúc nộp) để bảo đảm không có cập nhật xen vào giữa.
     */
    private static boolean sameSnapshot(ExistingAttendance a, ExistingAttendance b) {
        if (a == null || b == null)
            return a == null && b == null;
        return a.version() == b.version() && a.confirmed() == b.confirmed()
                && Objects.equals(a.actualIn(), b.actualIn())
                && Objects.equals(a.actualOut(), b.actualOut());
    }

    /**
     * Chức năng: Hàm tiện ích tạo nhanh kết quả Decision bị từ chối với giờ hiệu lực null.
     */
    private static Decision deny(Rejection r) {
        return new Decision(r, null, null);
    }
}
