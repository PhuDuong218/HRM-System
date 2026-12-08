package com.hrm.service;

import com.hrm.security.AuthenticatedAccount;
import java.util.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Current, server-side HR scope for personnel management. Never accepts actor IDs from the client.
 * Service xác định phạm vi phòng ban và danh sách nhân viên mà người dùng hiện tại (ADMIN, HR, Trưởng phòng hoặc chính chủ) được phép xem hoặc tác động.
 * {@code @Service}: đánh dấu bean tầng nghiệp vụ phân quyền phạm vi dữ liệu phía server.
 */
@Service
public class PersonnelScopeService {
 private final JdbcTemplate jdbc;
 /** Khởi tạo service với {@link JdbcTemplate} để truy vấn phạm vi phòng ban/nhân sự theo thời gian thực. */
 public PersonnelScopeService(JdbcTemplate jdbc){this.jdbc=jdbc;}
 /**
  * Chức năng: Lấy thông tin tài khoản đã xác thực từ {@link SecurityContextHolder}.
  * Kết quả: {@link AuthenticatedAccount} hiện tại hoặc {@code null} nếu chưa đăng nhập.
  */
 public static AuthenticatedAccount current(){var a=SecurityContextHolder.getContext().getAuthentication();return a!=null&&a.isAuthenticated()&&a.getPrincipal() instanceof AuthenticatedAccount p?p:null;}
 /**
  * Chức năng: Kiểm tra người dùng hiện tại có mang vai trò {@code HR} hay không.
  * Kết quả: {@code true} nếu đang đăng nhập với vai trò HR.
  */
 public static boolean isHr(){var a=current();return a!=null&&"HR".equals(a.roleCode());}
 /**
  * Read access is separate from mutation rights and is re-evaluated against effective assignments.
  * Chức năng: Kiểm tra quyền đọc dữ liệu cá nhân/nhạy cảm của một nhân viên.
  * Đầu vào: {@code employeeId} của nhân viên cần kiểm tra.
  * Xử lý & Kết quả: Cho phép nếu người gọi là {@code ADMIN}, chính nhân viên đó, {@code HR} được giao phòng ban tương ứng hoặc Trưởng phòng đang quản lý nhân viên đó.
  */
 public boolean canReadPrivate(long employeeId){var a=current();return a!=null&&("ADMIN".equals(a.roleCode())||Objects.equals(a.employeeId(),employeeId)||("HR".equals(a.roleCode())&&employees().contains(employeeId))||headEmployees().contains(employeeId));}
 /**
  * Chức năng: Lấy danh sách {@code employee_id} thuộc các phòng ban mà người dùng hiện tại đang giữ chức Trưởng phòng ({@code TRUONG_PHONG}) và còn hiệu lực.
  * Xử lý & Kết quả: Truy vấn SQL theo múi giờ Việt Nam ({@code SE Asia Standard Time}) đối chiếu phân công hiệu lực của trưởng phòng và nhân viên đang làm việc; trả về rỗng nếu chưa đăng nhập.
  */
 public List<Long> headEmployees(){var actor=current();if(actor==null)return List.of();
  return jdbc.queryForList("""
   SELECT DISTINCT member.employee_id FROM dbo.employee_assignments head
   JOIN dbo.positions p ON p.position_id=head.position_id AND p.position_code='TRUONG_PHONG'
   JOIN dbo.employees leader ON leader.employee_id=head.employee_id AND leader.employment_status='DANG_LAM'
   JOIN dbo.employee_assignments member ON member.department_id=head.department_id
   JOIN dbo.employees e ON e.employee_id=member.employee_id AND e.employment_status='DANG_LAM'
   WHERE head.employee_id=?
    AND head.effective_from<=CONVERT(date,SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time')
    AND (head.effective_to IS NULL OR head.effective_to>CONVERT(date,SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time'))
    AND member.effective_from<=CONVERT(date,SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time')
    AND (member.effective_to IS NULL OR member.effective_to>CONVERT(date,SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time'))
   """,Long.class,actor.employeeId());
 }
 /**
  * Chức năng: Kiểm tra người dùng hiện tại có đang là Trưởng phòng quản lý ít nhất một nhân viên hay không.
  * Kết quả: {@code true} nếu {@link #headEmployees()} khác rỗng.
  */
 public boolean isCurrentHead(){return !headEmployees().isEmpty();}
 /**
  * Chức năng: Tổng hợp danh sách ID nhân viên mà người dùng hiện tại được phép xem dữ liệu.
  * Xử lý & Kết quả: Trả về {@code null} nếu là {@code ADMIN} (không giới hạn), ngược lại gộp phạm vi {@code HR} và nhân viên dưới quyền Trưởng phòng (hoặc {@code [-1L]} nếu không có quyền).
  */
 public List<Long> readableEmployees(){var actor=current();if(actor==null||"ADMIN".equals(actor.roleCode()))return null;
  var ids=new java.util.LinkedHashSet<Long>();if("HR".equals(actor.roleCode()))ids.addAll(employees());ids.addAll(headEmployees());return ids.isEmpty()?List.of(-1L):List.copyOf(ids);}
 /**
  * Chức năng: Lấy danh sách {@code department_id} còn hiệu lực được phân công cho tài khoản {@code HR} hiện tại.
  * Xử lý & Kết quả: Truy vấn bảng {@code dbo.hr_department_scopes} lọc phạm vi chưa bị thu hồi và còn hiệu lực UTC; trả về {@code [-1L]} nếu không có phạm vi để an toàn cho mệnh đề {@code IN}.
  */
 public List<Long> departments(){var a=current();if(a==null||!"HR".equals(a.roleCode()))return List.of(-1L);
 var ids=jdbc.queryForList("SELECT DISTINCT department_id FROM dbo.hr_department_scopes WHERE hr_account_id=? AND revoked_at IS NULL AND effective_from<=SYSUTCDATETIME() AND (effective_to IS NULL OR effective_to>SYSUTCDATETIME())",Long.class,a.accountId());return ids.isEmpty()?List.of(-1L):ids;}
 /**
  * Chức năng: Lấy danh sách {@code employee_id} thuộc phạm vi phòng ban của {@code HR} hiện tại.
  * Xử lý & Kết quả: Bao gồm nhân viên {@code DANG_LAM} có phân công hiện hành và nhân viên {@code DA_NGHI} theo phân công gần nhất trong các phòng ban được giao; trả về {@code [-1L]} nếu rỗng.
  */
 public List<Long> employees(){var a=current();if(a==null||!"HR".equals(a.roleCode()))return List.of(-1L);
 var ids=jdbc.queryForList("""
 SELECT DISTINCT e.employee_id FROM dbo.employees e JOIN dbo.employee_assignments a ON a.employee_id=e.employee_id
 JOIN dbo.hr_department_scopes s ON s.department_id=a.department_id
 WHERE s.hr_account_id=? AND s.revoked_at IS NULL AND s.effective_from<=SYSUTCDATETIME()
 AND (s.effective_to IS NULL OR s.effective_to>SYSUTCDATETIME())
 AND a.effective_from<=CONVERT(date,SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time')
 AND ((e.employment_status='DANG_LAM' AND (a.effective_to IS NULL OR a.effective_to>CONVERT(date,SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time')))
 OR (e.employment_status='DA_NGHI' AND NOT EXISTS(SELECT 1 FROM dbo.employee_assignments newer WHERE newer.employee_id=e.employee_id AND newer.effective_from>a.effective_from AND newer.effective_from<=CONVERT(date,SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time'))))
 """,Long.class,a.accountId());return ids.isEmpty()?List.of(-1L):ids;}
 /**
  * Chức năng: Kiểm tra quyền truy cập đối với một nhân viên cụ thể theo chế độ đọc hoặc ghi.
  * Đầu vào: {@code id} nhân viên và cờ {@code read} ({@code true} nếu chỉ đọc).
  * Xử lý & Kết quả: Cho qua nếu là {@code ADMIN}, chính chủ/Trưởng phòng (khi {@code read=true}) hoặc {@code HR} đúng phạm vi; ngược lại ném lỗi 403 {@code FORBIDDEN}.
  */
 public void employee(long id,boolean read){var a=current();if(a==null)throw denied();if("ADMIN".equals(a.roleCode()))return;if(read&&(Objects.equals(a.employeeId(),id)||headEmployees().contains(id)))return;if("HR".equals(a.roleCode())&&employees().contains(id))return;throw denied();}
 /**
  * Chức năng: Kiểm tra quyền quản lý/chỉnh sửa dữ liệu của một nhân viên (chặt hơn quyền đọc, không cho chính chủ hoặc Trưởng phòng tự sửa).
  * Đầu vào: {@code id} nhân viên mục tiêu.
  * Xử lý & Kết quả: Chỉ cho phép {@code ADMIN} hoặc {@code HR} phụ trách phòng ban chứa nhân viên đó; nếu không đạt ném 403 {@code FORBIDDEN}.
  */
 public void managedEmployee(long id){var a=current();if(a==null)throw denied();if("ADMIN".equals(a.roleCode()))return;if("HR".equals(a.roleCode())&&employees().contains(id))return;throw denied();}
 /**
  * Chức năng: Kiểm tra tài khoản {@code HR} hiện tại có quyền thao tác trên phòng ban chỉ định hay không.
  * Đầu vào: {@code id} phòng ban.
  * Xử lý & Kết quả: Nếu là {@code HR} mà phòng ban không nằm trong {@link #departments()} thì ném 403 {@code FORBIDDEN}.
  */
 public void department(long id){if(isHr()&&!departments().contains(id))throw denied();}
 /**
  * Chức năng: Tra cứu {@code employee_id} sở hữu một bản ghi nghiệp vụ dựa trên whitelist tên bảng và cột khóa chính.
  * Đầu vào: {@code table} tên bảng, {@code idColumn} tên cột khóa chính và {@code id} bản ghi.
  * Xử lý & Kết quả: Kiểm tra whitelist chống SQL injection, truy vấn {@code employee_id} và trả về kết quả (ném 404 nếu không thấy bản ghi).
  */
 public long employeeOf(String table,String idColumn,long id){
  // Whitelist các cặp bảng/khóa chính hợp lệ để ngăn chặn chèn mã SQL qua tên bảng hoặc tên cột
  if(!Map.of("employee_qualifications","employee_qualification_id","leave_entitlements","entitlement_id",
      "employee_requests","request_id","contracts","contract_id","employee_decisions","decision_id").getOrDefault(table, "").equals(idColumn))
   throw new IllegalArgumentException("Bảng hoặc khóa không hợp lệ");
  var rows=jdbc.queryForList("SELECT employee_id FROM dbo."+table+" WHERE "+idColumn+"=?",Long.class,id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy bản ghi");return rows.get(0);}
 /**
  * Chức năng: Tạo biểu thức điều kiện SQL {@code <column> IN (...)} lọc theo danh sách nhân viên trong phạm vi của {@code HR} hiện tại.
  * Đầu vào: {@code column} tên cột {@code employee_id} trong câu truy vấn.
  * Kết quả: Chuỗi điều kiện SQL sẵn sàng ghép vào mệnh đề {@code WHERE}.
  */
 public String sqlEmployees(String column){return column+" IN ("+employees().stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","))+")";}
 /** Tạo ngoại lệ HTTP 403 {@code FORBIDDEN} khi người dùng truy cập đối tượng ngoài phạm vi phòng ban được giao. */
 private static ResponseStatusException denied(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"Đối tượng nằm ngoài phạm vi phòng ban được giao");}
}
