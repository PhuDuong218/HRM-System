package com.hrm.service;

import java.security.Principal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service quản lý hộp thư thông báo người dùng: lấy danh sách phân trang, đếm chưa đọc, đánh dấu đã đọc và điều hướng tới màn hình chi tiết.
 * Annotation @Service đánh dấu bean tầng dịch vụ; sử dụng @Autowired để tiêm phụ thuộc các service nghiệp vụ liên quan.
 */
@Service
public class NotificationService {
 @org.springframework.beans.factory.annotation.Autowired private DepartmentReviewService departmentReviews;
 @org.springframework.beans.factory.annotation.Autowired private AttendancePortalService attendance;
 private final JdbcTemplate db;private final PersonnelAccessService access;private final NotificationPublisher publisher;private final EmployeeRequestService requests;
 /**
  * Khởi tạo NotificationService với JdbcTemplate, kiểm tra quyền truy cập, publisher và service đơn từ nhân viên.
  */
 public NotificationService(JdbcTemplate db,PersonnelAccessService access,NotificationPublisher publisher,EmployeeRequestService requests){this.db=db;this.access=access;this.publisher=publisher;this.requests=requests;}
 /**
  * Chức năng: Xác thực thông báo đang bật và lấy accountId của người dùng hiện tại.
  * Đầu vào: Principal (thông tin đăng nhập).
  * Xử lý & Kết quả: Ném 503 SERVICE_UNAVAILABLE nếu thông báo chưa bật; trả về accountId qua PersonnelAccessService.
  */
 private long owner(Principal p){if(!publisher.enabled())throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Thông báo chưa được kích hoạt");return access.actor(p).accountId();}
 /**
  * DTO (Record) đóng gói dữ liệu hộp thư thông báo phân trang kèm tổng số phần tử, số lượng chưa đọc và mốc snapshotId.
  */
 public record Inbox(List<Map<String,Object>> items,long totalElements,int page,int totalPages,long unreadCount,long snapshotId){}
 /**
  * Chức năng: Lấy danh sách thông báo của người dùng hiện tại có phân trang và lọc theo trạng thái đã đọc/chưa đọc.
  * Đầu vào / Annotation: @Transactional(readOnly=true) tối ưu truy vấn chỉ đọc; tham số read, page, size, snapshot (mốc ổn định phân trang) và Principal.
  * Xử lý & Kết quả: Truy vấn bảng dbo.Notifications cố định theo snapshotId để tránh nhảy trang khi có thông báo mới, trả về Inbox.
  */
 @Transactional(readOnly=true)
 public Inbox list(Boolean read,int page,int size,Long snapshot,Principal p){
  // Xác thực chủ sở hữu và kiểm tra tính hợp lệ của tham số phân trang (tối đa 50 dòng/trang) và mốc snapshot
  long owner=owner(p);if(page<0||size<1||size>50||snapshot!=null&&snapshot<0)throw PersonnelWorkflowSupport.bad("Phân trang không hợp lệ");
  long limit=snapshot==null?db.queryForObject("SELECT COALESCE(MAX(notification_id),0) FROM dbo.Notifications WHERE recipient_id=?",Long.class,owner):snapshot;
  String filter=read==null?"":" AND is_read=?";List<Object> args=new ArrayList<>(List.of(owner,limit));if(read!=null)args.add(read);
  // Đếm tổng số bản ghi khớp điều kiện trong phạm vi snapshot và lấy danh sách theo trang
  long count=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.Notifications WHERE recipient_id=? AND notification_id<=?"+filter,Long.class,args.toArray());
  args.add((long)page*size);args.add(size);
  var rows=db.queryForList("SELECT notification_id AS id,event_type AS eventType,title,message,reference_type AS referenceType,reference_id AS referenceId,is_read AS isRead,CONVERT(varchar(23),created_at,126)+'Z' AS createdAt,CASE WHEN read_at IS NOT NULL THEN CONVERT(varchar(23),read_at,126)+'Z' END AS readAt FROM dbo.Notifications WHERE recipient_id=? AND notification_id<=?"+filter+" ORDER BY notification_id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",args.toArray());
  return new Inbox(rows,count,page,(int)((count+size-1)/size),count(owner),limit);
 }
 /**
  * Chức năng: Đếm số lượng thông báo chưa đọc (is_read=0) của một tài khoản.
  */
 private long count(long owner){return db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.Notifications WHERE recipient_id=? AND is_read=0",Long.class,owner);}
 /**
  * Chức năng: Lấy số lượng thông báo chưa đọc của người dùng hiện tại.
  * Annotation: @Transactional(readOnly=true).
  * Kết quả: Trả về Map chứa khóa unreadCount.
  */
 @Transactional(readOnly=true)
 public Map<String,Long> unread(Principal p){return Map.of("unreadCount",count(owner(p)));}
 /**
  * Chức năng: Đánh dấu một thông báo cụ thể của người dùng là đã đọc.
  * Đầu vào / Annotation: @Transactional đảm bảo tính nguyên tử; id thông báo và Principal.
  * Xử lý & Kết quả: Kiểm tra thông báo tồn tại đúng người nhận (404 nếu không thấy) rồi cập nhật is_read=1 và read_at.
  */
 @Transactional
 public void read(long id,Principal p){long owner=owner(p);
  var exists=db.queryForList("SELECT notification_id FROM dbo.Notifications WHERE notification_id=? AND recipient_id=?",Long.class,id,owner);
  // Chỉ cho phép đánh dấu đọc nếu thông báo tồn tại và thuộc về đúng người nhận
  if(exists.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy thông báo");
  db.update("UPDATE dbo.Notifications SET is_read=1,read_at=SYSUTCDATETIME() WHERE notification_id=? AND recipient_id=? AND is_read=0",id,owner);
 }
 /**
  * Chức năng: Đánh dấu tất cả thông báo chưa đọc từ mốc throughId trở về trước là đã đọc.
  * Đầu vào / Annotation: @Transactional; throughId (mốc notification_id tối đa) và Principal.
  */
 @Transactional
 public void readAll(long throughId,Principal p){if(throughId<0)throw PersonnelWorkflowSupport.bad("Mốc thông báo không hợp lệ");long owner=owner(p);db.update("UPDATE dbo.Notifications SET is_read=1,read_at=SYSUTCDATETIME() WHERE recipient_id=? AND notification_id<=? AND is_read=0",owner,throughId);}
 /**
  * Chức năng: Phân giải đích điều hướng (route) và tải thông tin chi tiết khi người dùng bấm vào một thông báo.
  * Đầu vào: id thông báo và Principal của người đang đăng nhập.
  * Xử lý & Kết quả: Tùy theo reference_type (OT phòng ban, quy trình duyệt, lịch/bản ghi chấm công, đơn giải trình, phiếu lương, đơn từ nhân viên) sẽ kiểm tra lại phân quyền hiện tại và trả về dữ liệu chi tiết kèm đường dẫn frontend.
  */
 public Map<String,Object> target(long id,Principal p){long owner=owner(p);
  var rows=db.queryForList("SELECT reference_type,reference_id FROM dbo.Notifications WHERE notification_id=? AND recipient_id=?",id,owner);
  // Xác minh quyền sở hữu thông báo của người dùng trước khi mở dữ liệu tham chiếu
  if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy thông báo");
  var row=rows.get(0);
  // Thông báo duyệt tăng ca cấp phòng ban -> lấy chi tiết qua DepartmentReviewService và điều hướng về /department/reviews
  if("department_ot_requests".equals(row.get("reference_type"))){long reference=((Number)row.get("reference_id")).longValue();var actor=access.actor(p);var identity=new com.hrm.security.AuthenticatedAccount(actor.accountId(),actor.employeeId(),p.getName(),actor.role());var detail=departmentReviews.detail(identity,"OT",reference);detail.put("requestCode",detail.get("code"));detail.put("requestType","OT");detail.put("status",detail.get("sourceStatus"));return Map.of("referenceType","department_ot_requests","referenceId",reference,"detail",detail,"route","/department/reviews","reviewKind","OT");}
  // Thông báo quy trình duyệt phòng ban -> phân biệt người duyệt (/department/reviews) với nhân viên chủ đơn (/overtime hoặc /attendance)
  if("department_workflow_reviews".equals(row.get("reference_type"))){long reference=((Number)row.get("reference_id")).longValue();var detail=departmentReviews.notification(reference,p,access);boolean ot="OT".equals(detail.get("source_type"));long source=((Number)detail.get("source_id")).longValue();var actor=access.actor(p);boolean mine=((Number)detail.get("employee_id")).longValue()==actor.employeeId();if(!mine&&"EMPLOYEE".equals(actor.role()))return Map.of("referenceType","department_workflow_reviews","referenceId",source,"detail",detail,"route","/department/reviews","reviewKind",ot?"OT":"ATTENDANCE");return Map.of("referenceType",ot?"overtime_requests":"attendance_portal_requests","referenceId",source,"detail",detail,"route",ot?"/overtime":"/attendance","mine",mine);}
  // Thông báo nhắc bổ sung công theo lịch làm việc (attendance_schedules)
  if("attendance_schedules".equals(row.get("reference_type"))){
   long schedule = ((Number)row.get("reference_id")).longValue();
   var actor = access.actor(p);
   var identity = new com.hrm.security.AuthenticatedAccount(actor.accountId(),actor.employeeId(),p.getName(),actor.role());
   var record = attendance.detail(identity,true,schedule).row();
   return Map.of("referenceType","attendance_records","referenceId",schedule,"scheduleId",schedule,"mine",true,
       "detail",Map.of("requestCode","Công ngày "+record.workDate(),"reason","Bổ sung giờ chấm công còn thiếu"));
  }
  // Thông báo chi tiết bản ghi chấm công (attendance_records), kiểm tra lại quyền sở hữu cá nhân
  if("attendance_records".equals(row.get("reference_type"))){
   long reference=((Number)row.get("reference_id")).longValue();var actor=access.actor(p);
   var identity=new com.hrm.security.AuthenticatedAccount(actor.accountId(),actor.employeeId(),p.getName(),actor.role());
   long schedule=db.queryForObject("SELECT schedule_id FROM dbo.attendance_records WHERE attendance_id=? AND invalidated_at IS NULL",Long.class,reference);
   var record=attendance.detail(identity,true,schedule).row(); // Ownership is checked again by the personal-detail service.
   var detail=new LinkedHashMap<String,Object>();detail.put("requestCode","Công ngày "+record.workDate());detail.put("status",record.verificationStatus());detail.put("proposedStart",record.actualStart());detail.put("proposedEnd",record.actualEnd());detail.put("reason","Chi tiết chấm công của bạn");
   return Map.of("referenceType","attendance_records","referenceId",reference,"detail",detail,"scheduleId",schedule,"mine",true);
  }
  // Thông báo đơn yêu cầu chấm công qua cổng nhân viên (attendance_portal_requests)
  if("attendance_portal_requests".equals(row.get("reference_type"))){
   long reference=((Number)row.get("reference_id")).longValue();var actor=access.actor(p);
   var identity=new com.hrm.security.AuthenticatedAccount(actor.accountId(),actor.employeeId(),p.getName(),actor.role());
   var senders=db.queryForList("SELECT submitted_by FROM dbo.attendance_portal_requests WHERE request_id=?",Long.class,reference);
   if(senders.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Yêu cầu không còn tồn tại");
   // EMPLOYEE chỉ được xem đơn do chính mình gửi; đơn của người khác thuộc phạm vi ADMIN/HR
   if("EMPLOYEE".equals(actor.role())&&senders.get(0)!=actor.accountId()){
    throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Yêu cầu công do ADMIN hoặc HR phụ trách xử lý.");
   }
   var request=attendance.request(identity,senders.get(0)==actor.accountId(),reference).request();
   var detail=new LinkedHashMap<String,Object>();detail.put("requestCode",request.requestCode());detail.put("requestType","ATTENDANCE_REQUEST");detail.put("status",request.status());detail.put("reason",request.reason());detail.put("submittedAt",request.submittedAt()+"Z");detail.put("proposedStart",request.proposedStart());detail.put("proposedEnd",request.proposedEnd());detail.put("decisionReason",request.decisionReason());detail.put("receiver",request.receiver());detail.put("receivedAt",request.receivedAt()==null?null:request.receivedAt()+"Z");detail.put("processedAt",request.processedAt()==null?null:request.processedAt()+"Z");
   return Map.of("referenceType","attendance_portal_requests","referenceId",reference,"detail",detail,"mine",senders.get(0)==actor.accountId());
  }
  // Thông báo phát hành phiếu lương -> điều hướng tới trang /payroll
  if("payslips".equals(row.get("reference_type"))){
   long reference=((Number)row.get("reference_id")).longValue();
   return Map.of("referenceType","payslips","referenceId",reference,"payslipId",reference,"mine",true,"route","/payroll");
  }
  // Mặc định còn lại chỉ hỗ trợ loại employee_requests; kiểm tra lại RBAC/phạm vi qua EmployeeRequestService
  if(!"employee_requests".equals(row.get("reference_type")))throw new ResponseStatusException(HttpStatus.CONFLICT,"Chưa hỗ trợ mở loại thông báo này");
  long reference=((Number)row.get("reference_id")).longValue();var detail=requests.detail(reference,p); // Re-evaluate current RBAC/scope; old notifications never grant access.
  return Map.of("referenceType","employee_requests","referenceId",reference,"detail",detail,"mine",((Number)detail.get("employeeId")).longValue()==access.actor(p).employeeId(),"route",java.util.Set.of("ADMIN","HR").contains(access.actor(p).role())?"/requests":"/requests/head");
 }
}
