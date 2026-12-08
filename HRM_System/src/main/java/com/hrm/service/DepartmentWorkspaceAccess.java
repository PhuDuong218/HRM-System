package com.hrm.service;
import java.time.*;import java.util.*;import com.hrm.security.AuthenticatedAccount;import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.stereotype.Service;import org.springframework.web.server.ResponseStatusException;import org.springframework.http.HttpStatus;
/**
 * Service kiểm tra phân quyền và phạm vi phòng ban cho không gian làm việc của Trưởng phòng (Department Workspace).
 * Đánh dấu @Service; xác thực trực tiếp trên CSDL dựa vào vai trò hiện tại và nhiệm kỳ TRUONG_PHONG còn hiệu lực.
 */
@Service public class DepartmentWorkspaceAccess {
 /** Khởi tạo service với JdbcTemplate để truy vấn phân công và tài khoản. */
 private final JdbcTemplate db;public DepartmentWorkspaceAccess(JdbcTemplate db){this.db=db;}
 /**
  * Chức năng: Lấy ngày hiện tại theo múi giờ Việt Nam (Asia/Ho_Chi_Minh).
  * Đầu vào: Không có.
  * Xử lý & Kết quả: Trả về LocalDate phục vụ kiểm tra hiệu lực nhiệm kỳ và phân công.
  */
 public LocalDate today(){return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));}
 /**
  * Chức năng: Lấy danh sách ID các phòng ban mà tài khoản hiện tại đang làm Trưởng phòng tại ngày hôm nay.
  * Đầu vào: p (AuthenticatedAccount từ phiên đăng nhập).
  * Xử lý & Kết quả: Kiểm tra tài khoản active, nhân viên DANG_LAM, đúng roleCode và có phân công TRUONG_PHONG còn hiệu lực; trả về List<Long> departmentId hoặc ném 403.
  */
 public List<Long> departments(AuthenticatedAccount p){
  // Chặn nếu thiếu thông tin xác thực tài khoản hoặc nhân viên
  if(p==null||p.accountId()==null||p.employeeId()==null)throw denied();
  var roles=db.queryForList("SELECT r.role_code FROM dbo.accounts a JOIN dbo.roles r ON r.role_id=a.role_id JOIN dbo.employees e ON e.employee_id=a.employee_id WHERE a.account_id=? AND a.employee_id=? AND a.is_active=1 AND e.employment_status='DANG_LAM'",String.class,p.accountId(),p.employeeId());
  // Đảm bảo vai trò trong token khớp với trạng thái tài khoản/nhân viên đang hoạt động trong DB
  if(roles.size()!=1||!roles.get(0).equals(p.roleCode()))throw denied();
  var ids=db.queryForList("SELECT DISTINCT h.department_id FROM dbo.employee_assignments h WITH(HOLDLOCK) JOIN dbo.positions p ON p.position_id=h.position_id WHERE h.employee_id=? AND p.position_code='TRUONG_PHONG' AND h.effective_from<=? AND (h.effective_to IS NULL OR h.effective_to>?)",Long.class,p.employeeId(),today(),today());
  // Từ chối truy cập nếu nhân viên không giữ chức vụ Trưởng phòng tại thời điểm hiện tại
  if(ids.isEmpty())throw denied();return ids;
 }
 /**
  * Chức năng: Sinh đoạn điều kiện SQL (EXISTS) giới hạn nhân viên thuộc các phòng ban mà Trưởng phòng đang phụ trách tại ngày xét.
  * Đầu vào: p (tài khoản Trưởng phòng), employee (biểu thức cột employee_id), date (biểu thức ngày kiểm tra hiệu lực).
  * Xử lý & Kết quả: Gọi departments(p) lấy danh sách phòng ban hợp lệ và ghép thành mệnh đề SQL lọc theo employee_assignments.
  */
 public String predicate(AuthenticatedAccount p,String employee,String date){return "EXISTS(SELECT 1 FROM dbo.employee_assignments member WITH(HOLDLOCK) WHERE member.employee_id="+employee+" AND member.department_id IN ("+departments(p).stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","))+") AND member.effective_from<="+date+" AND (member.effective_to IS NULL OR member.effective_to>"+date+"))";}
 /**
  * Chức năng: Kiểm tra Trưởng phòng có quyền đọc hoặc ghi dữ liệu (như xếp lịch) đối với một nhân viên tại ngày cụ thể hay không.
  * Đầu vào: p (tài khoản Trưởng phòng), id (employeeId mục tiêu), date (ngày hiệu lực cần kiểm tra), write (true nếu là thao tác ghi/xếp ca).
  * Xử lý & Kết quả: Xác nhận nhân viên nằm trong phòng ban phụ trách tại date; nếu write=true thì chặn tự sửa cho chính mình và yêu cầu nhân viên đang làm việc có tài khoản EMPLOYEE active.
  */
 public void employee(AuthenticatedAccount p,long id,LocalDate date,boolean write){
  String scope=predicate(p,"e.employee_id","CAST(? AS date)");
  Long n=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.employees e WHERE e.employee_id=? AND "+scope,Long.class,id,date,date);
  // Từ chối nếu nhân viên không thuộc phòng ban phụ trách tại ngày được xét
  if(n==null||n!=1)throw denied();
  // Khi thao tác ghi (xếp/hủy lịch): không cho tự thao tác lên chính mình và chỉ áp dụng cho nhân viên đang làm việc có tài khoản EMPLOYEE
  if(write){if(Objects.equals(id,p.employeeId()))throw denied();Long eligible=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.employees e WHERE e.employee_id=? AND e.employment_status='DANG_LAM' AND e.termination_date IS NULL AND e.hire_date<=? AND EXISTS(SELECT 1 FROM dbo.accounts a JOIN dbo.roles r ON r.role_id=a.role_id WHERE a.employee_id=e.employee_id AND a.is_active=1 AND r.role_code='EMPLOYEE')",Long.class,id,date);if(eligible==null||eligible!=1)throw denied();}
 }
 /**
  * Chức năng: Tạo ngoại lệ chuẩn hóa khi vi phạm phạm vi phòng ban hoặc hết nhiệm kỳ Trưởng phòng.
  * Đầu vào: Không có.
  * Xử lý & Kết quả: Trả về ResponseStatusException với mã HTTP 403 Forbidden.
  */
 public static ResponseStatusException denied(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"Ngoài phạm vi phòng ban phụ trách hoặc nhiệm kỳ trưởng phòng đã hết hiệu lực");}
}
