
package com.hrm.controller;

import java.security.Principal;

import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;

import com.hrm.dto.EmployeeTransferRequestDTO;
import com.hrm.dto.EmployeeAssignmentDTO;
import com.hrm.service.EmployeeAssignmentService;

/**
 * Controller quản lý lịch sử phân công phòng ban, chức vụ và nghiệp vụ điều chuyển nhân sự.
 * Không cố định tiền tố đường dẫn chung ở {@code @RequestMapping} vì kết hợp cả endpoint {@code /employee-assignments} và {@code /employees/{id}/...}.
 * {@code @RestController} đánh dấu REST API trả về JSON.
 */
@RestController
@RequestMapping
public class EmployeeAssignmentController {

    private final EmployeeAssignmentService assignmentService;
    private final com.hrm.service.DepartmentHeadAccessService access;
    private final com.hrm.service.EmployeeTransferAuditService transfers;

    /**
     * Khởi tạo controller với các service phân công, kiểm tra quyền quản lý và điều chuyển có ghi audit.
     */
    public EmployeeAssignmentController(
            EmployeeAssignmentService assignmentService,
            com.hrm.service.DepartmentHeadAccessService access,
            com.hrm.service.EmployeeTransferAuditService transfers) {
        this.assignmentService = assignmentService;
        this.access=access; this.transfers=transfers;
    }

    /**
     * Chức năng: Lấy danh sách phân công nhân sự toàn hệ thống có phân trang (GET /employee-assignments).
     * Đầu vào / Annotation: {@code @RequestParam page} (mặc định 0), {@code size} (mặc định 10) và {@link Principal} của tài khoản đang đăng nhập.
     * Xử lý & Kết quả: Kiểm tra quyền quản lý qua {@code access.requireManager(principal)}, sau đó gọi {@code assignmentService.getAssignmentsPage(page, size)} trả về {@link Page}.
     */
    @GetMapping("/employee-assignments")
public Page<EmployeeAssignmentDTO> getAllAssignments(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int size, Principal principal) {

    // Xác thực tài khoản hiện tại có quyền quản lý nhân sự trước khi xem toàn bộ danh sách phân công
    access.requireManager(principal);
    return assignmentService.getAssignmentsPage(page, size);
}

    /**
     * Chức năng: Lấy lịch sử phân công, thuyên chuyển của một nhân viên cụ thể theo trang (GET /employees/{id}/assignments).
     * Đầu vào / Annotation: {@code @PathVariable id} là mã nhân viên, {@code @RequestParam page}, {@code size} và {@link Principal}.
     * Xử lý & Kết quả: Kiểm tra quyền quản lý qua {@code access.requireManager(principal)} và gọi {@code assignmentService.getHistoryPage(id, page, size)}.
     */
@GetMapping("/employees/{id}/assignments")
public Page<EmployeeAssignmentDTO> getEmployeeHistory(
        @PathVariable Long id,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int size, Principal principal) {

    // Kiểm tra quyền quản lý của người gọi trước khi truy xuất lịch sử công tác
    access.requireManager(principal);
    return assignmentService.getHistoryPage(id, page, size);
}


    /**
     * Chức năng: Điều chuyển nhân viên sang phòng ban hoặc chức vụ mới (PUT /employees/{id}/transfer).
     * Đầu vào / Annotation: {@code @PathVariable id} là mã nhân viên, {@code @Valid @RequestBody} kiểm tra {@link EmployeeTransferRequestDTO}, {@link Principal} xác định người thực hiện.
     * Xử lý & Kết quả: Xác thực quyền quản lý qua {@code access.requireManager(principal)} rồi gọi {@code transfers.transfer(...)} để cập nhật phân công, ghi audit và trả về {@link EmployeeAssignmentDTO}.
     */
    @PutMapping("/employees/{id}/transfer")
    public EmployeeAssignmentDTO transferEmployee(
            @PathVariable Long id,
            @Valid @RequestBody EmployeeTransferRequestDTO request, Principal principal) {

        return transfers.transfer(id, request, access.requireManager(principal));
    }

}
