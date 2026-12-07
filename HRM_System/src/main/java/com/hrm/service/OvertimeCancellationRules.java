package com.hrm.service;

import java.time.LocalDateTime;
import java.util.Objects;

/** Read-only decision helper; never substitutes TU_CHOI for DA_HUY. */
/** Read-only decision helper; never substitutes TU_CHOI for DA_HUY. */
/**
 * Lớp quy tắc chỉ đọc quyết định hướng xử lý khi người dùng yêu cầu hủy đơn tăng ca (OT).
 * Không bao giờ đánh đồng trạng thái từ chối (TU_CHOI) với đã hủy (DA_HUY).
 */
public final class OvertimeCancellationRules {
    /**
     * Constructor private ngăn khởi tạo lớp tiện ích tĩnh.
     */
    private OvertimeCancellationRules() {
    }

    /**
     * Enum biểu diễn các quyết định hủy đơn OT theo trạng thái hiện tại.
     */
    public enum Decision {
        // CANCEL_PENDING: Hủy trực tiếp đơn đang chờ duyệt; REQUIRE_APPROVAL: Đơn đã duyệt chưa diễn ra cần gửi yêu cầu duyệt hủy; NOT_CANCELLABLE: Không thể hủy
        CANCEL_PENDING, REQUIRE_APPROVAL, NOT_CANCELLABLE
    }

    /**
     * Chức năng: Đánh giá khả năng và phương thức hủy của một đơn OT.
     * Đầu vào: status (trạng thái đơn), hasRecordedActual (đã có giờ thực tế hay chưa), requestedStart (giờ bắt đầu dự kiến), now (thời điểm hiện tại).
     * Xử lý & Kết quả: Trả về CANCEL_PENDING nếu CHO_DUYET chưa chấm công; REQUIRE_APPROVAL nếu DA_DUYET chưa tới giờ bắt đầu và chưa chấm công; còn lại trả NOT_CANCELLABLE.
     */
    public static Decision evaluate(String status, boolean hasRecordedActual,
            LocalDateTime requestedStart, LocalDateTime now) {
        Objects.requireNonNull(status);
        Objects.requireNonNull(requestedStart);
        Objects.requireNonNull(now);
        // Đơn đang chờ duyệt và chưa ghi nhận giờ thực tế có thể hủy trực tiếp
        if ("CHO_DUYET".equals(status) && !hasRecordedActual)
            return Decision.CANCEL_PENDING;
        // Đơn đã duyệt nhưng chưa đến giờ bắt đầu và chưa có giờ thực tế phải gửi yêu cầu duyệt hủy
        if ("DA_DUYET".equals(status) && !hasRecordedActual && now.isBefore(requestedStart))
            return Decision.REQUIRE_APPROVAL;
        return Decision.NOT_CANCELLABLE;
    }
}
