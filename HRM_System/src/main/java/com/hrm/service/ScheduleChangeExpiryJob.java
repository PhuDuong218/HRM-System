package com.hrm.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Expires outstanding change requests after the original shift start. */
/**
 * Tác vụ chạy định kỳ (background job) tự động chuyển các đơn xin đổi lịch quá hạn sang hết hiệu lực.
 * @Service đăng ký job này thành Spring bean để Spring Scheduler tự động kích hoạt.
 */
@Service
public class ScheduleChangeExpiryJob {
    private final JdbcTemplate db;

    /**
     * Khởi tạo job với JdbcTemplate để thực thi truy vấn SQL trực tiếp xuống cơ sở dữ liệu.
     */
    public ScheduleChangeExpiryJob(JdbcTemplate db) {
        this.db = db;
    }

    /**
     * Chức năng: Quét và đánh dấu hết hiệu lực (HET_HIEU_LUC) các đơn đổi lịch đang chờ duyệt khi đã đến giờ bắt đầu ca gốc.
     * Đầu vào / Annotation: @Scheduled cấu hình chu kỳ quét mặc định 60 giây; @Transactional("scheduleTransactionManager") bọc toàn bộ lô cập nhật và ghi audit log.
     * Xử lý & Kết quả: Khóa tối đa 100 đơn quá hạn trong employee_requests, cập nhật trạng thái và ghi nhật ký vào audit_logs.
     */
    @Scheduled(fixedDelayString = "${hrm.schedule-change.expiry-scan-ms:60000}")
    @Transactional("scheduleTransactionManager")
    public void expirePending() {
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        // Lấy tối đa 100 đơn đổi lịch chờ duyệt đã tới/quá giờ ca gốc, khóa hàng để tránh xử lý trùng
        var expired = db.query("""
                SELECT TOP (100) r.request_id
                FROM dbo.employee_requests r WITH(UPDLOCK,HOLDLOCK)
                JOIN dbo.schedule_change_request_details d ON d.request_id=r.request_id
                WHERE r.request_type='DOI_LICH' AND r.status='CHO_DUYET' AND d.original_start<=?
                ORDER BY d.original_start,r.request_id
                """, (rs, i) -> rs.getLong(1), now);
        for (long id : expired) {
            int updated = db.update("""
                    UPDATE dbo.employee_requests SET status='HET_HIEU_LUC',processed_at=SYSUTCDATETIME(),
                    processed_by=NULL,rejection_reason=NULL
                    WHERE request_id=? AND status='CHO_DUYET'
                    """, id);
            // Chỉ ghi audit log khi bản ghi thực sự chuyển trạng thái thành công
            if (updated == 1) {
                db.update("""
                        INSERT dbo.audit_logs(actor_account_id,action,target_table,target_record_key,reason)
                        VALUES(NULL,'SCHEDULE_CHANGE_EXPIRED','employee_requests',?,?)
                        """, Long.toString(id), "Expired at original shift start");
            }
        }
    }
}
