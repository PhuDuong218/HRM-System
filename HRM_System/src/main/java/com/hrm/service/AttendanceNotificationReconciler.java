package com.hrm.service;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
/**
 * Tác vụ đối soát định kỳ (reconciler) nhằm phát hiện và gửi bù thông báo cho các yêu cầu
 * chấm công đang ở trạng thái chờ xử lý (CHO_XU_LY) nhưng bị sót trong bảng NotificationOutbox.
 *
 * @Component: Đăng ký bean vào Spring container để bộ lập lịch tự động quản lý.
 */
@Component
public class AttendanceNotificationReconciler {
 private final JdbcTemplate db;private final NotificationPublisher publisher;private final AttendanceNotifications notifications;
 /**
  * Chức năng: Khởi tạo tác vụ đối soát với JdbcTemplate, NotificationPublisher và AttendanceNotifications.
  */
 public AttendanceNotificationReconciler(JdbcTemplate db,NotificationPublisher publisher,AttendanceNotifications notifications){this.db=db;this.publisher=publisher;this.notifications=notifications;}
 /**
  * Chức năng: Quét định kỳ tối đa 100 yêu cầu chấm công CHO_XU_LY chưa có bản ghi outbox SUBMITTED
  *            và gọi đối soát để phát bù thông báo.
  * Đầu vào: @Scheduled chạy lặp lại mỗi 30 giây sau độ trễ khởi động 7 giây.
  * Xử lý & Kết quả: Thoát sớm nếu tính năng thông báo đang tắt; ngược lại truy vấn DB theo
  *                  idempotency_key trong NotificationOutbox và gọi notifications.reconcile(id).
  */
 @Scheduled(fixedDelay=30000,initialDelay=7000)
 public void run(){if(!publisher.enabled())return;
  for(long id:db.queryForList("SELECT TOP(100) r.request_id FROM dbo.attendance_portal_requests r WHERE r.status='CHO_XU_LY' AND NOT EXISTS(SELECT 1 FROM dbo.NotificationOutbox o WHERE o.idempotency_key=CONCAT('attendance_portal_requests:',r.request_id,':SUBMITTED')) ORDER BY r.request_id",Long.class))notifications.reconcile(id);
 }
}
