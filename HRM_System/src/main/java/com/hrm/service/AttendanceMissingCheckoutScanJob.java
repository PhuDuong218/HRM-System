package com.hrm.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tác vụ chạy nền (job) rà soát định kỳ các ca thiếu check-out quá hạn ở chế độ chỉ đọc;
 * chỉ ghi log tổng số lượng phát hiện (không ghi danh tính nhân viên hay mã chấm công).
 *
 * @Component: Đăng ký bean tác vụ nền vào Spring container.
 * @ConditionalOnProperty: Mặc định tắt, chỉ kích hoạt khi cấu hình hrm.attendance.missing-checkout-scan-enabled=true.
 */
/**
 * Disabled by default. Read-only recurring detection; cannot flag rows in DB or
 * notify HR without a durable store and approved RBAC routing design.
 * Logs only aggregate counts; never logs employee names or attendance IDs.
 */
@Component
@ConditionalOnProperty(name = "hrm.attendance.missing-checkout-scan-enabled", havingValue = "true")
public final class AttendanceMissingCheckoutScanJob {
    private static final Logger log = LoggerFactory.getLogger(AttendanceMissingCheckoutScanJob.class);
    private final AttendanceMissingCheckoutQueryService query;

    /**
     * Chức năng: Khởi tạo job với service truy vấn các ca quá hạn check-out.
     */
    public AttendanceMissingCheckoutScanJob(AttendanceMissingCheckoutQueryService query) {
        this.query = query;
    }

    /**
     * Chức năng: Thực hiện quét định kỳ các bản ghi thiếu check-out quá hạn và ghi log tổng số lượng.
     * Đầu vào: @Scheduled chạy lặp lại theo khoảng trễ cấu hình (mặc định 300.000 ms = 5 phút).
     * Xử lý & Kết quả: Gọi query.findExpiredCheckouts(1000) và ghi log mức INFO nếu số lượng > 0.
     */
    @Scheduled(fixedDelayString = "${hrm.attendance.missing-checkout-scan-delay-ms:300000}")
    public void scan() {
        int count = query.findExpiredCheckouts(1000).size();
        // Chỉ ghi log tổng số lượng khi có ca quá hạn để tránh lộ thông tin cá nhân
        if (count > 0)
            log.info("Expired check-outs discovered in read-only scan (up to 1000): {}", count);
    }
}
