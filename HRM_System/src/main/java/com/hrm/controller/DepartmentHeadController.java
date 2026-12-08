package com.hrm.controller;

import java.security.Principal;
import java.time.LocalDate;
import com.hrm.dto.*;
import com.hrm.service.DepartmentHeadService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Controller quản lý việc bổ nhiệm, miễn nhiệm và tra cứu lịch sử trưởng phòng của từng phòng ban.
 * Đường dẫn API gốc: {@code /departments/{departmentId}/head}.
 * {@code @RestController}: xử lý REST API; {@code @RequestMapping}: gắn tiền tố URL theo mã phòng ban.
 */
@RestController
@RequestMapping("/departments/{departmentId}/head")
public class DepartmentHeadController {
    private final DepartmentHeadService service;
    /** Khởi tạo controller với service nghiệp vụ quản lý trưởng phòng. */
    public DepartmentHeadController(DepartmentHeadService service) { this.service=service; }

    /**
     * Chức năng: Lấy thông tin trưởng phòng hiện tại hoặc tại một mốc ngày cụ thể (GET /departments/{departmentId}/head).
     * Đầu vào: {@code @PathVariable} departmentId; {@code @RequestParam} asOf (tùy chọn, ngày ISO); Principal để kiểm tra quyền.
     * Xử lý & Kết quả: Gọi {@code DepartmentHeadService.getHead}; trả về 200 OK kèm {@code DepartmentHeadDTO} hoặc 204 No Content nếu chưa có trưởng phòng.
     */
    @GetMapping
    public ResponseEntity<DepartmentHeadDTO> get(@PathVariable Long departmentId,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate asOf, Principal principal) {
        var head=service.getHead(departmentId,asOf,principal);
        // Nếu phòng ban không có trưởng phòng tại mốc thời gian cần xem thì trả về HTTP 204
        return head==null?ResponseEntity.noContent().build():ResponseEntity.ok(head);
    }

    /**
     * Chức năng: Xem lịch sử các nhiệm kỳ trưởng phòng của phòng ban có phân trang (GET /departments/{departmentId}/head/history).
     * Đầu vào: {@code @PathVariable} departmentId; {@code @RequestParam} page (mặc định 0), size (mặc định 10); Principal.
     * Xử lý & Kết quả: Gọi {@code DepartmentHeadService.history} và trả về {@code PageResponse<DepartmentHeadDTO>}.
     */
    @GetMapping("/history")
    public PageResponse<DepartmentHeadDTO> history(@PathVariable Long departmentId,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size,Principal principal) {
        return service.history(departmentId,page,size,principal);
    }

    /**
     * Chức năng: Lấy danh sách ứng viên nhân viên đủ điều kiện bổ nhiệm làm trưởng phòng (GET /departments/{departmentId}/head/candidates).
     * Đầu vào: {@code @PathVariable} departmentId; {@code @RequestParam} page, size; Principal.
     * Xử lý & Kết quả: Gọi {@code DepartmentHeadService.candidates} và trả về {@code PageResponse<EmployeeAssignmentDTO>}.
     */
    @GetMapping("/candidates")
    public PageResponse<EmployeeAssignmentDTO> candidates(@PathVariable Long departmentId,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size,Principal principal) {
        return service.candidates(departmentId,page,size,principal);
    }

    /**
     * Chức năng: Bổ nhiệm trưởng phòng mới cho phòng ban (PUT /departments/{departmentId}/head).
     * Đầu vào: {@code @PathVariable} departmentId; {@code @Valid @RequestBody} request thông tin bổ nhiệm; Principal.
     * Xử lý & Kết quả: Gọi {@code DepartmentHeadService.appoint} và trả về {@code DepartmentHeadDTO} mới được bổ nhiệm.
     */
    @PutMapping
    public DepartmentHeadDTO appoint(@PathVariable Long departmentId,@Valid @RequestBody DepartmentHeadRequest request,Principal principal) {
        return service.appoint(departmentId,request,principal);
    }

    /**
     * Chức năng: Kết thúc nhiệm kỳ (miễn nhiệm) trưởng phòng hiện tại (POST /departments/{departmentId}/head/end, mã 204 No Content).
     * Đầu vào: {@code @PathVariable} departmentId; {@code @Valid @RequestBody} request ngày kết thúc/lý do; Principal.
     * Xử lý & Kết quả: Gọi {@code DepartmentHeadService.end} để đóng nhiệm kỳ hiện hành, không trả về nội dung.
     */
    @PostMapping("/end")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void end(@PathVariable Long departmentId,@Valid @RequestBody DepartmentHeadEndRequest request,Principal principal) {
        service.end(departmentId,request,principal);
    }
}
