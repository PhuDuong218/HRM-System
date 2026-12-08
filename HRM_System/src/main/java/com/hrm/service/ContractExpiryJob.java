package com.hrm.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Tác vụ chạy định kỳ (batch job) tự động rà soát và chuyển trạng thái các hợp đồng lao động đã hết hạn.
 * {@code @Component}: Đăng ký bean trong Spring; {@code @ConditionalOnProperty}: chỉ kích hoạt khi
 * thuộc tính {@code hrm.contracts.expiry-job-enabled} là {@code true} (mặc định bật nếu không khai báo).
 */
@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
    name="hrm.contracts.expiry-job-enabled", havingValue="true", matchIfMissing=true)
public class ContractExpiryJob {
    private static final Logger log=LoggerFactory.getLogger(ContractExpiryJob.class);
    private final ContractLifecycleService lifecycle;
    /**
     * Chức năng: Khởi tạo job với service quản lý vòng đời hợp đồng.
     * Đầu vào: {@code lifecycle} dùng để truy vấn và đóng từng hợp đồng quá hạn.
     */
    public ContractExpiryJob(ContractLifecycleService lifecycle) { this.lifecycle=lifecycle; }

    /**
     * Chức năng: Chạy kiểm tra hợp đồng hết hạn ngay khi ứng dụng khởi động hoàn tất.
     * Annotation: {@code @EventListener(ApplicationReadyEvent.class)} lắng nghe sự kiện hệ thống sẵn sàng.
     * Xử lý & Kết quả: Gọi {@link #run()} để xử lý các hợp đồng đã quá hạn trong thời gian hệ thống ngừng chạy.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() { run(); }

    /**
     * Chức năng: Thực thi job định kỳ lúc 00:05 mỗi ngày (múi giờ Asia/Bangkok) để đóng hợp đồng hết hiệu lực.
     * Annotation: {@code @Scheduled} cấu hình lịch chạy cron tự động hằng ngày.
     * Xử lý & Kết quả: Lặp lấy từng lô ID quá hạn qua {@code lifecycle.expiredIds()}, gọi {@code lifecycle.closeExpired(id)}
     * và dừng ngay nếu có lỗi để tránh lặp vô hạn.
     */
    @Scheduled(cron="0 5 0 * * *",zone="Asia/Bangkok")
    public void run() {
        while (true) {
            var ids=lifecycle.expiredIds();
            // Dừng vòng lặp khi không còn hợp đồng nào quá hạn cần xử lý
            if (ids.isEmpty()) return;
            boolean failed=false;
            for (Long id:ids) {
                try { lifecycle.closeExpired(id); }
                catch (Exception ex) {
                    failed=true;
                    log.error("Không cập nhật được trạng thái hợp đồng ID={}",id,ex);
                }
            }
            // Không lặp vô hạn cùng bản lỗi. Xem log và xử lý trước lần chạy lại.
            if (failed) return;
        }
    }
}