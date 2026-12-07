package com.hrm.service;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.jdbc.core.JdbcTemplate;
import org.slf4j.Logger;import org.slf4j.LoggerFactory;
/**
 * Tác vụ nền (Scheduler) điều phối gửi thông báo từ bảng hàng đợi NotificationOutbox.
 * Annotation @Component giúp Spring tự động quản lý bean để chạy lịch định kỳ.
 */
@Component
public class NotificationDispatcher {
 private static final Logger log=LoggerFactory.getLogger(NotificationDispatcher.class);
 private final JdbcTemplate db;private final NotificationPublisher publisher;private final NotificationDelivery delivery;
 /**
  * Khởi tạo bộ điều phối thông báo với các thành phần truy vấn DB, kiểm tra cấu hình và giao nhận.
  */
 public NotificationDispatcher(JdbcTemplate db,NotificationPublisher publisher,NotificationDelivery delivery){this.db=db;this.publisher=publisher;this.delivery=delivery;}
 /**
  * Chức năng: Quét định kỳ tối đa 25 sự kiện thông báo đang chờ (PENDING) hoặc thử lại (RETRY) để gửi.
  * Annotation: @Scheduled cấu hình chu kỳ chạy lặp (mặc định 1000ms) và độ trễ khởi động (mặc định 5000ms).
  * Xử lý & Kết quả: Nếu tính năng thông báo đang bật, đọc NotificationOutbox qua JdbcTemplate và gọi delivery.deliver(id); lỗi sẽ gọi delivery.failed(id).
  */
 @Scheduled(fixedDelayString="${hrm.notifications.dispatch-ms:1000}",initialDelayString="${hrm.notifications.initial-delay-ms:5000}")
 public void run(){if(!publisher.enabled())return;
  // Lấy tối đa 25 sự kiện thông báo ở trạng thái PENDING hoặc RETRY đã đến thời điểm gửi
  for(String id:db.queryForList("SELECT TOP(25) CONVERT(varchar(36),event_id) FROM dbo.NotificationOutbox WHERE status IN ('PENDING','RETRY') AND available_at<=SYSUTCDATETIME() ORDER BY created_at,event_id",String.class)){
   // Gửi sự kiện; nếu xảy ra ngoại lệ thì ghi cảnh báo và đánh dấu thất bại để thử lại sau
   try{delivery.deliver(id);}catch(RuntimeException e){log.warn("Notification delivery failed for event {} ({})",id,e.getClass().getSimpleName());delivery.failed(id);}
  }
 }
}
