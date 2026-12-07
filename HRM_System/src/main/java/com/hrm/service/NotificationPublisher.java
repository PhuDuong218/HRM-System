package com.hrm.service;

import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

/** Called inside the business transaction. Never catch and suppress persistence failures. */
/**
 * Service ghi nhận sự kiện thông báo vào bảng Outbox trong cùng transaction nghiệp vụ (mô hình Transactional Outbox).
 * Annotation @Service đánh dấu lớp xử lý nghiệp vụ thuộc tầng Service của Spring.
 */
@Service
public class NotificationPublisher {
 private final JdbcTemplate db;private final boolean enabled;
 /**
  * Khởi tạo NotificationPublisher với JdbcTemplate và cờ bật/tắt thông báo.
  * Đầu vào: @Value("${hrm.notifications.enabled:false}") đọc cấu hình bật/tắt hệ thống thông báo (mặc định false).
  */
 public NotificationPublisher(JdbcTemplate db,@Value("${hrm.notifications.enabled:false}") boolean enabled){this.db=db;this.enabled=enabled;}
 /**
  * Chức năng: Kiểm tra tính năng thông báo có đang được bật hay không.
  * Kết quả: Trả về true nếu hrm.notifications.enabled được bật.
  */
 public boolean enabled(){return enabled;}
 /**
  * Chức năng: Đưa sự kiện thông báo vào bảng NotificationOutbox và danh sách người nhận NotificationOutboxRecipients.
  * Đầu vào: key (khóa chống trùng lặp), actor (tài khoản thực hiện thao tác), type/title/message (nội dung), referenceType/referenceId (đối tượng liên quan), recipients (danh sách ID người nhận).
  * Xử lý & Kết quả: Yêu cầu transaction đang hoạt động, loại actor khỏi người nhận, khóa kiểm tra trùng key và chèn dữ liệu Outbox.
  */
 public void enqueue(String key,Long actor,String type,String title,String message,String referenceType,long referenceId,Collection<Long> recipients){
  if(!enabled)return;
  // Bắt buộc chạy bên trong một transaction nghiệp vụ để đảm bảo tính toàn vẹn dữ liệu Outbox
  if(!org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive())throw new org.springframework.transaction.IllegalTransactionStateException("Outbox requires a business transaction");
  // Lọc các recipientId hợp lệ (>0) và loại bỏ chính người thực hiện (actor) để không tự gửi thông báo cho mình
  var ids=new TreeSet<Long>();for(Long id:recipients)if(id!=null&&id>0)ids.add(id);if(actor!=null)ids.remove(actor);if(ids.isEmpty())return;
  // Kiểm tra tính hợp lệ của khóa chống trùng (idempotency_key) và mã đối tượng tham chiếu
  if(key==null||key.isBlank()||key.length()>200||referenceId<=0)throw new IllegalArgumentException("Invalid notification event");
  // Range lock + UNIQUE key handles retries without aborting an outer transaction on duplicate inserts.
  // Dùng khóa UPDLOCK, HOLDLOCK kiểm tra sự kiện đã tồn tại theo idempotency_key trước khi chèn mới
  var existing=db.queryForList("SELECT event_id FROM dbo.NotificationOutbox WITH(UPDLOCK,HOLDLOCK) WHERE idempotency_key=?",String.class,key);
  if(!existing.isEmpty())return;
  String event=UUID.randomUUID().toString();
  db.update("INSERT dbo.NotificationOutbox(event_id,idempotency_key,actor_id,event_type,title,message,reference_type,reference_id) VALUES(?,?,?,?,?,?,?,?)",event,key,actor,type,title,message,referenceType,referenceId);
  for(long id:ids)db.update("INSERT dbo.NotificationOutboxRecipients(event_id,recipient_id) VALUES(?,?)",event,id);
 }
}
