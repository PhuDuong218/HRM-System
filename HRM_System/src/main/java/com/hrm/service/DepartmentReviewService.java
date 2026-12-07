package com.hrm.service;
import java.time.*;import java.util.*;import com.hrm.security.AuthenticatedAccount;import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;import org.springframework.http.HttpStatus;import org.springframework.web.server.ResponseStatusException;
/**
 * Service tra cứu chi tiết đơn tăng ca (OT), điều chỉnh chấm công (ATTENDANCE) và thông báo duyệt đơn trong phạm vi phòng ban.
 * Đánh dấu @Service; sử dụng JdbcTemplate tạo mã băm (fingerprint) để đối soát nội dung đơn nguồn với lịch sử rà soát.
 */
@Service public class DepartmentReviewService {
 private final JdbcTemplate db;private final DepartmentWorkspaceAccess access;private final NotificationPublisher notices;
 /** Khởi tạo service với JdbcTemplate, DepartmentWorkspaceAccess (kiểm tra phạm vi phòng ban) và NotificationPublisher. */
 public DepartmentReviewService(JdbcTemplate db,DepartmentWorkspaceAccess access,NotificationPublisher notices){this.db=db;this.access=access;this.notices=notices;}
 /** Câu SQL gộp nguồn đơn tăng ca (OT) và đơn giải trình/điều chỉnh chấm công (ATTENDANCE) kèm mã băm SHA2_256 phát hiện sửa đổi nội dung. */
 public static final String SOURCES="""
  (SELECT 'OT' kind,o.overtime_id id,o.employee_id,o.request_code code,o.requested_start starts,o.requested_end ends,o.reason,o.status sourceStatus,o.submitted_at submitted,
    CONVERT(varchar(64),HASHBYTES('SHA2_256',CONCAT(o.requested_start,'|',o.requested_end,'|',o.reason,'|',o.work_content,'|',(SELECT b.break_start,b.break_end FROM dbo.overtime_requested_breaks b WHERE b.overtime_id=o.overtime_id AND b.is_active=1 ORDER BY b.break_start,b.break_end FOR JSON PATH))),2) fingerprint FROM dbo.overtime_requests o
   UNION ALL SELECT 'ATTENDANCE',r.request_id,s.employee_id,r.request_code,COALESCE(r.proposed_start,s.planned_start),COALESCE(r.proposed_end,s.planned_end),r.reason,r.status,r.submitted_at,
    CONVERT(varchar(64),HASHBYTES('SHA2_256',CONCAT(r.proposed_start,'|',r.proposed_end,'|',r.proposed_break_minutes,'|',r.reason)),2) FROM dbo.attendance_portal_requests r JOIN dbo.work_schedules s ON s.schedule_id=r.schedule_id) source
  """;
 /**
  * Chức năng: Truy vấn thông tin gốc của đơn OT hoặc đơn điều chỉnh chấm công theo loại và ID.
  * Đầu vào: kind ("OT" hoặc "ATTENDANCE"), id (ID đơn dương).
  * Xử lý & Kết quả: Kiểm tra tham số hợp lệ, truy vấn SOURCES kết hợp bảng employees; trả về Map dữ liệu đơn hoặc ném 400/404.
  */
 public Map<String,Object> source(String kind,long id){if(!Set.of("OT","ATTENDANCE").contains(kind)||id<=0)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Loại đơn không hợp lệ");var rows=db.queryForList("SELECT source.*,e.employee_code employeeCode,e.full_name fullName FROM "+SOURCES+" JOIN dbo.employees e ON e.employee_id=source.employee_id WHERE source.kind=? AND source.id=?",kind,id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy đơn");return rows.get(0);}
 /**
  * Chức năng: Lấy chi tiết đơn kèm lịch sử tác động (audit_logs) và kết quả rà soát khớp theo mã băm hiện tại.
  * Đầu vào: p (tài khoản Trưởng phòng), kind (loại đơn), id (ID đơn).
  * Xử lý & Kết quả: Gọi source() lấy đơn, kiểm tra phạm vi nhân viên qua access.employee(), bổ sung history và review vào kết quả trả về.
  */
 public Map<String,Object> detail(AuthenticatedAccount p,String kind,long id){var row=source(kind,id);access.employee(p,((Number)row.get("employee_id")).longValue(),((java.sql.Timestamp)row.get("starts")).toLocalDateTime().toLocalDate(),false);row.put("history",db.queryForList("SELECT l.occurred_at occurredAt,l.action,l.reason,a.username actor FROM dbo.audit_logs l LEFT JOIN dbo.accounts a ON a.account_id=l.actor_account_id WHERE l.target_table='department_workflow_reviews' AND l.target_record_key=? ORDER BY l.audit_id DESC",kind+":"+id));row.put("review",db.queryForList("SELECT r.decision,r.reason,r.decided_at decidedAt,a.username reviewer FROM dbo.department_workflow_reviews r JOIN dbo.accounts a ON a.account_id=r.reviewer_id WHERE r.source_type=? AND r.source_id=? AND r.source_fingerprint=?",kind,id,row.get("fingerprint")));return row;}
 /**
  * Chức năng: Chặn thao tác duyệt/từ chối đơn OT và chấm công từ vai trò Trưởng phòng theo quy định nghiệp vụ hiện hành.
  * Đầu vào: p, kind, id, approve, reason, expectedVersion.
  * Xử lý & Kết quả: Luôn ném lỗi 403 Forbidden với thông báo Trưởng phòng chỉ duyệt đơn nghỉ phép và nghỉ việc.
  */
 public void decide(AuthenticatedAccount p,String kind,long id,boolean approve,String reason,String expectedVersion){
  throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Trưởng phòng chỉ duyệt đơn nghỉ phép và nghỉ việc.");
 }
 /**
  * Chức năng: Lấy chi tiết bản ghi rà soát đơn từ thông báo (notification) kèm mã đơn gốc và trạng thái quyết định.
  * Đầu vào: reviewId (ID bản ghi rà soát), principal (người xem), personnel (service kiểm tra quyền nhân sự).
  * Xử lý & Kết quả: Kiểm tra quyền xem (chính chủ, Trưởng phòng phụ trách hoặc quản lý nhân sự), truy vấn lại mã đơn qua source() và trả về Map kết quả.
  */
 public Map<String,Object> notification(long reviewId,java.security.Principal principal,PersonnelAccessService personnel){var actor=personnel.actor(principal);var review=db.queryForMap("SELECT * FROM dbo.department_workflow_reviews WHERE review_id=?",reviewId);long employee=((Number)review.get("employee_id")).longValue();if(actor.employeeId()!=employee){var scope=new PersonnelScopeService(db);if("EMPLOYEE".equals(actor.role()))access.employee(new AuthenticatedAccount(actor.accountId(),actor.employeeId(),principal.getName(),actor.role()),employee,access.today(),false);else{personnel.manager(principal);scope.employee(employee,true);}}var result=new LinkedHashMap<String,Object>(review);result.put("requestCode",source(review.get("source_type").toString(),((Number)review.get("source_id")).longValue()).get("code"));result.put("status",review.get("decision"));return result;}
}
