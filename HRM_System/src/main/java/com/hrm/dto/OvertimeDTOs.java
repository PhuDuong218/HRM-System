package com.hrm.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Lớp tiện ích (final class) gom nhóm toàn bộ các DTO (dạng Java Record) cho phân hệ Tăng ca (Overtime).
 * Bao gồm các DTO đầu vào (đăng ký, duyệt/từ chối, hủy, ghi nhận giờ thực tế) và đầu ra (xem chi tiết, phân bổ ngày công, dữ liệu chuyển sang tính lương).
 */
public final class OvertimeDTOs {
        /**
         * Constructor private để ngăn việc khởi tạo đối tượng từ lớp gom nhóm DTO tĩnh này.
         */
        private OvertimeDTOs() {
        }

        /** Used for both registration and editing a pending request. */
        /**
         * DTO nhận dữ liệu khi nhân viên đăng ký mới hoặc chỉnh sửa đơn tăng ca đang chờ duyệt.
         * Kiểm tra @NotNull thời gian bắt đầu/kết thúc, @NotBlank lý do và @Valid cho danh sách khoảng nghỉ giữa ca.
         */
        public record Register(@NotNull LocalDateTime requestedStart,
                        @NotNull LocalDateTime requestedEnd,
                        @NotBlank String reason, @Valid List<BreakInput> breaks, String workContent) {
            /**
             * Chức năng: Constructor rút gọn dùng khi tạo đơn tăng ca không kèm danh sách khoảng nghỉ và nội dung công việc chi tiết.
             * Đầu vào: thời gian bắt đầu, thời gian kết thúc và lý do tăng ca; gán mặc định breaks rỗng và workContent là null.
             */
            public Register(LocalDateTime start, LocalDateTime end, String reason){this(start,end,reason,List.of(),null);}
        }

        /**
         * DTO nhận lý do bắt buộc (@NotBlank) khi quản lý từ chối đơn đăng ký tăng ca.
         */
        public record Reject(@NotBlank String reason) {
        }

        /**
         * DTO nhận lý do bắt buộc (@NotBlank) khi nhân viên hoặc quản lý hủy đơn tăng ca.
         */
        public record Cancel(@NotBlank String reason) {
        }

        /**
         * DTO nhận lý do bắt buộc (@NotBlank) khi mở lại bước xác nhận giờ tăng ca thực tế.
         */
        public record ReopenConfirmation(@NotBlank String reason) {
        }

        /**
         * DTO nhận ghi chú xử lý (@NotBlank) khi xem xét các trường hợp tăng ca vượt hạn mức (overflow).
         */
        public record OverflowReview(@NotBlank String note) {
        }

        /**
         * DTO biểu diễn một khoảng thời gian nghỉ giải lao/nghỉ giữa ca trong thời gian tăng ca; bắt buộc đủ giờ bắt đầu và kết thúc (@NotNull).
         */
        public record BreakInput(@NotNull LocalDateTime breakStart, @NotNull LocalDateTime breakEnd) {
        }

        /**
         * Whole actual time is recorded as-is. Detailed breaks are preferred; when
         * given, the total is their sum (actualBreakMinutes, if present, must match).
         * reason is mandatory when an existing actual record is being adjusted.
         */
        /**
         * DTO dùng để ghi nhận hoặc điều chỉnh thời gian tăng ca thực tế đã làm.
         * Ràng buộc @NotNull thời gian thực tế, @Min(0) số phút nghỉ và @Valid cho từng khoảng nghỉ chi tiết; reason bắt buộc khi chỉnh sửa bản ghi đã xác nhận.
         */
        public record Actual(@NotNull LocalDateTime actualStart,
                        @NotNull LocalDateTime actualEnd,
                        @Min(0) Integer actualBreakMinutes,
                        @Valid List<BreakInput> breaks,
                        String reason) {
        }

        /**
         * DTO hiển thị thông tin một khoảng nghỉ giữa ca đã lưu trong hệ thống.
         */
        public record BreakView(long breakId, LocalDateTime breakStart, LocalDateTime breakEnd) {
        }

        /**
         * DTO hiển thị chi tiết phân bổ số phút tăng ca theo từng ngày làm việc (số phút ghi nhận, hợp lệ, vượt hạn mức và giờ làm thường).
         */
        public record AllocationView(LocalDate workDate, LocalDateTime segmentStart, LocalDateTime segmentEnd,
                        int breakMinutes, int recognizableMinutes, int validMinutes, int overflowMinutes,
                        int regularNetMinutes, int otherOtMinutes) {
        }

        /** status: CHO_DUYET | DA_DUYET | TU_CHOI | DA_HUY (effective status). */
        /**
         * DTO hiển thị thông tin tổng quan của một đơn tăng ca (thông tin đăng ký, trạng thái duyệt, giờ thực tế và kết quả tính phút hợp lệ/vượt mức).
         */
        public record OvertimeView(long overtimeId, long employeeId, String requestCode,
                        LocalDateTime requestedStart, LocalDateTime requestedEnd,
                        String reason, String status, Long processedBy, String rejectionReason,
                        LocalDateTime actualStart, LocalDateTime actualEnd,
                        int actualBreakMinutes, Long confirmedBy,
                        Integer validMinutes, Integer overflowMinutes, String overflowStatus) {
        }

        /**
         * DTO trả về chi tiết đầy đủ của một đơn tăng ca, gộp thông tin đơn, danh sách giờ nghỉ giữa ca và bảng phân bổ theo ngày.
         */
        public record OvertimeDetail(OvertimeView request, List<BreakView> breaks, List<AllocationView> allocations) {
        }

        /**
         * One eligible OT allocation on one calendar day (input for payroll, no money
         * computed).
         */
        /**
         * DTO biểu diễn một dòng dữ liệu giờ tăng ca hợp lệ theo từng ngày của nhân viên để làm đầu vào cho bộ phận tính lương (Payroll).
         */
        public record PayrollInputRow(long employeeId, String employeeCode, long overtimeId, String requestCode,
                        LocalDate workDate, int validMinutes) {
        }

        /**
         * DTO tổng hợp tổng số phút tăng ca hợp lệ của một nhân viên trong kỳ lương.
         */
        public record PayrollInputTotal(long employeeId, String employeeCode, long totalValidMinutes) {
        }

        /**
         * DTO gói toàn bộ dữ liệu tăng ca hợp lệ trong một kỳ công/kỳ lương (gồm bảng tổng hợp theo nhân viên và chi tiết từng ngày).
         */
        public record PayrollInputs(long periodId, String periodCode, LocalDate periodStart,
                        LocalDate periodEndExclusive,
                        List<PayrollInputTotal> totals, List<PayrollInputRow> rows) {
        }
}
