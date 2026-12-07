package com.hrm.controller;

import com.hrm.dto.*;
import com.hrm.service.PersonnelSearchService;
import java.security.Principal;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

/**
 * Controller REST phục vụ tìm kiếm và lọc phân trang dữ liệu phân công nhân sự và bằng cấp chuyên môn.
 * Đánh dấu {@code @RestController} để cung cấp các endpoint tìm kiếm {@code /employee-assignments/search} và {@code /employee-qualifications/search}.
 */
@RestController
public class PersonnelSearchController {
 private final PersonnelSearchService service;
 /**
  * Khởi tạo controller với {@code PersonnelSearchService} đảm nhiệm logic tìm kiếm nhân sự.
  */
 public PersonnelSearchController(PersonnelSearchService service){this.service=service;}
 /**
  * Chức năng: Tìm kiếm và phân trang lịch sử/hồ sơ phân công nhân sự ({@code GET /employee-assignments/search}).
  * Đầu vào: {@code Principal} người dùng hiện tại, các {@code @RequestParam} lọc ({@code employeeId}, {@code departmentId}, {@code positionId}, {@code keyword}, ngày hiệu lực {@code asOf}) và phân trang {@code page}, {@code size}.
  * Xử lý & Kết quả: Gọi {@code service.assignments(...)} áp dụng phân quyền phạm vi và trả về {@code Page<EmployeeAssignmentDTO>}.
  */
 @GetMapping("/employee-assignments/search")
 public Page<EmployeeAssignmentDTO> assignments(Principal p,@RequestParam(required=false) Long employeeId,@RequestParam(required=false) Long departmentId,@RequestParam(required=false) Long positionId,@RequestParam(defaultValue="") String keyword,@RequestParam(required=false) LocalDate asOf,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size){
  return service.assignments(p,employeeId,departmentId,positionId,keyword,asOf,page,size);
 }
 /**
  * Chức năng: Tìm kiếm và phân trang bằng cấp/trình độ chuyên môn của nhân viên ({@code GET /employee-qualifications/search}).
  * Đầu vào: {@code Principal} người dùng hiện tại, các {@code @RequestParam} lọc ({@code employeeId}, {@code qualificationLevelId}, {@code primary}, khoảng năm {@code yearFrom}-{@code yearTo}, {@code keyword}, hiệu lực {@code validity}, bậc tối thiểu {@code minimumRank}) và {@code page}, {@code size}.
  * Xử lý & Kết quả: Gọi {@code service.qualifications(...)} để lọc theo điều kiện và trả về {@code Page<EmployeeQualificationDTO>}.
  */
 @GetMapping("/employee-qualifications/search")
 public Page<EmployeeQualificationDTO> qualifications(Principal p,@RequestParam(required=false) Long employeeId,@RequestParam(required=false) Long qualificationLevelId,@RequestParam(required=false) Boolean primary,@RequestParam(required=false) Integer yearFrom,@RequestParam(required=false) Integer yearTo,@RequestParam(defaultValue="") String keyword,@RequestParam(required=false) String validity,@RequestParam(required=false) Integer minimumRank,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size){
  return service.qualifications(p,employeeId,qualificationLevelId,primary,yearFrom,yearTo,keyword,validity,minimumRank,page,size);
 }
 /**
  * Chức năng: Phương thức nạp chồng (overload) tìm kiếm bằng cấp nhân viên với bộ tiêu chí cơ bản không lọc theo {@code validity} và {@code minimumRank}.
  * Đầu vào: {@code Principal}, các bộ lọc nhân viên, trình độ, bằng chính, khoảng năm, từ khóa và tham số phân trang {@code page}, {@code size}.
  * Xử lý & Kết quả: Gọi {@code service.qualifications(...)} tương ứng và trả về {@code Page<EmployeeQualificationDTO>}.
  */
 public Page<EmployeeQualificationDTO> qualifications(Principal p,Long employeeId,Long qualificationLevelId,Boolean primary,Integer yearFrom,Integer yearTo,String keyword,int page,int size){
  return service.qualifications(p,employeeId,qualificationLevelId,primary,yearFrom,yearTo,keyword,page,size);
 }
}
