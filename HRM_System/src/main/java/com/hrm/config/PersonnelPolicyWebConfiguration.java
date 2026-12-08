package com.hrm.config;
import com.hrm.service.PersonnelScopeService;
import com.hrm.security.AuthenticatedAccount;
import jakarta.servlet.http.*;
import java.util.*;
import java.util.regex.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Cấu hình Web MVC đăng ký Interceptor kiểm soát phạm vi truy cập dữ liệu (data scope) cho phân hệ Nhân sự, Hợp đồng và Lương.
 * Annotation @Configuration đánh dấu lớp cấu hình WebMvcConfigurer của Spring MVC.
 */
@Configuration
public class PersonnelPolicyWebConfiguration implements WebMvcConfigurer {
 private final PersonnelScopeService scope;
 /**
  * Chức năng: Inject PersonnelScopeService để kiểm tra quyền truy cập theo phòng ban/nhân viên.
  */
 public PersonnelPolicyWebConfiguration(PersonnelScopeService scope){this.scope=scope;}
 private static final Set<String> CONTROLLERS=Set.of("EmployeeController","EmployeeDetailController","EmployeeTerminationController","EmployeeRehireController","EmployeeAssignmentController","EmployeeQualificationController","LeaveEntitlementController","DepartmentController","DepartmentHeadController","EmployeeRequestController","G1AuditController","PersonnelAuditController","ContractController","ContractSalaryTermController","EmployeeAllowanceController","EmployeeDecisionController","AllowanceCalculationController","DecisionPayrollController");
 /**
  * Chức năng: Đăng ký personnelInterceptor vào chuỗi xử lý HTTP request của Spring MVC.
  * Đầu vào / Annotation: @Override phương thức addInterceptors của WebMvcConfigurer.
  * Xử lý & Kết quả: Gắn interceptor áp dụng cho các endpoint thuộc danh sách CONTROLLERS.
  */
 @Override public void addInterceptors(InterceptorRegistry registry){registry.addInterceptor(personnelInterceptor());}
 /**
  * Chức năng: Tạo HandlerInterceptor kiểm tra quyền truy cập hồ sơ nhân sự, hợp đồng, quyết định và đơn từ trước khi vào Controller.
  * Xử lý & Kết quả: Trả về HandlerInterceptor chặn sớm các truy cập vượt phạm vi quản lý hoặc tự sửa thông tin liên hệ.
  */
 HandlerInterceptor personnelInterceptor(){return new HandlerInterceptor(){
 /**
  * Chức năng: Kiểm tra phân quyền dữ liệu trước khi Controller xử lý request.
  * Đầu vào / Annotation: @Override preHandle nhận HttpServletRequest, HttpServletResponse và handler đích.
  * Xử lý & Kết quả: Kiểm tra phạm vi nhân viên/phòng ban theo vai trò HR và chặn tự sửa thông tin liên hệ, trả về true nếu hợp lệ.
  */
 @Override public boolean preHandle(HttpServletRequest request,HttpServletResponse response,Object handler){
 // Chỉ áp dụng kiểm tra cho các HandlerMethod thuộc nhóm Controller nhân sự/hợp đồng/lương
 if(!(handler instanceof HandlerMethod method)||!CONTROLLERS.contains(method.getBeanType().getSimpleName()))return true;
 AuthenticatedAccount actor=PersonnelScopeService.current();if(actor==null)return true; // Authentication filter handles missing JWT.
 String path=request.getRequestURI(),verb=request.getMethod();boolean read="GET".equals(verb);
 var employee=Pattern.compile("^/employees/(\\d+)(?:/.*)?$").matcher(path);
 // Kiểm tra quyền truy cập các API theo mã nhân viên (/employees/{id}) và chặn tự ý sửa thông tin liên hệ cá nhân
 if(employee.matches()){
  long id=recordId(employee.group(1));
  if("HR".equals(actor.roleCode())&&Set.of("ContractSalaryTermController","EmployeeAllowanceController","AllowanceCalculationController","DecisionPayrollController").contains(method.getBeanType().getSimpleName()))scope.managedEmployee(id);else scope.employee(id,read);
  if(!read&&path.endsWith("/contact")&&Objects.equals(actor.employeeId(),id))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Không được tự sửa thông tin liên hệ");
 }
 // Nếu người dùng là HR, kiểm tra tiếp phạm vi quản lý đối với phòng ban, phép năm, bằng cấp, đơn từ, hợp đồng và quyết định
 if("HR".equals(actor.roleCode())){
  var dept=Pattern.compile("^/departments/(\\d+)(?:/.*)?$").matcher(path);if(dept.matches())scope.department(recordId(dept.group(1)));
  var balance=Pattern.compile("^/employee-requests/balances/(\\d+)$").matcher(path);
  if(balance.matches())scope.employee(recordId(balance.group(1)),true);
  for(var entry:Map.of("employee-qualifications",new String[]{"employee_qualifications","employee_qualification_id"},"leave-entitlements",new String[]{"leave_entitlements","entitlement_id"},"employee-requests",new String[]{"employee_requests","request_id"},"contracts",new String[]{"contracts","contract_id"},"employee-decisions",new String[]{"employee_decisions","decision_id"}).entrySet()){
   var match=Pattern.compile("^/"+entry.getKey()+"/(\\d+)(?:/.*)?$").matcher(path);
   if(match.matches()){
    long owner=scope.employeeOf(entry.getValue()[0],entry.getValue()[1],recordId(match.group(1)));
    if(entry.getKey().equals("contracts")||entry.getKey().equals("employee-decisions"))scope.managedEmployee(owner);else scope.employee(owner,read);
   }
  }
  for(String key:List.of("employeeId")){String id=request.getParameter(key);if(id!=null&&id.matches("[0-9]+"))scope.employee(recordId(id),read);}

 }
 return true;
 }};}
 /**
  * Chức năng: Chuyển chuỗi ID từ đường dẫn hoặc query param sang kiểu long an toàn.
  * Đầu vào: Chuỗi value chứa mã bản ghi.
  * Xử lý & Kết quả: Trả về giá trị long hoặc ném lỗi 400 Bad Request nếu không đúng định dạng số.
  */
 static long recordId(String value) {
  try {return Long.parseLong(value);}
  catch(NumberFormatException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Mã bản ghi không hợp lệ");}
 }
}
