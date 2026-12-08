
package com.hrm.controller;

import java.security.Principal;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hrm.dto.EmployeeDTO;
import com.hrm.dto.EmployeeRequestDTO;
import com.hrm.dto.EmployeeUpdateRequestDTO;
import com.hrm.enums.EmploymentStatus;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.DepartmentHeadAccessService;
import com.hrm.service.EmployeeCreationAuditService;
import com.hrm.service.EmployeeService;
import com.hrm.service.EmployeeTerminationAuditService;

import jakarta.validation.Valid;

/**
 * Controller trung tâm quản lý hồ sơ nhân viên (xem danh sách, tìm kiếm, thêm mới, cập nhật và xử lý nghỉ việc).
 * Đường dẫn API gốc: {@code /employees}.
 * {@code @RestController} đánh dấu controller REST trả JSON; {@code @RequestMapping("/employees")} khai báo tiền tố endpoint chung.
 */
@RestController
@RequestMapping("/employees")
public class EmployeeController {

    private final EmployeeService employeeService;
    private final DepartmentHeadAccessService accessService;
    private final EmployeeTerminationAuditService terminationAudit;
    private final EmployeeCreationAuditService creationAudit;

    /**
     * Khởi tạo controller với các service nghiệp vụ nhân sự, phân quyền đọc dữ liệu và ghi nhật ký tạo/nghỉ việc.
     */
    public EmployeeController(
            EmployeeService employeeService,
            DepartmentHeadAccessService accessService,
            EmployeeTerminationAuditService terminationAudit,
            EmployeeCreationAuditService creationAudit) {

        this.employeeService = employeeService;
        this.accessService = accessService;
        this.terminationAudit = terminationAudit;
        this.creationAudit = creationAudit;
    }

    // 1. Lay danh sach nhan vien
    // Giu kiem tra pham vi theo tai khoan dang nhap
    /**
     * Chức năng: Lấy toàn bộ danh sách nhân viên không phân trang (GET /employees khi không truyền {@code page} và {@code size}).
     * Đầu vào / Annotation: {@code @PreAuthorize} kiểm tra quyền đọc nhân sự qua {@code departmentHeadAccessService.canReadPersonnel(authentication)}; {@link Principal} lấy thông tin người dùng.
     * Xử lý & Kết quả: Nếu có {@link AuthenticatedAccount} thì gọi {@code employeeService.getAllEmployees(actor)} để lọc theo phạm vi tài khoản, ngược lại kiểm tra ID người gọi rồi trả về toàn bộ danh sách.
     */
    @GetMapping(params = { "!page", "!size" })
    @PreAuthorize("@departmentHeadAccessService.canReadPersonnel(authentication)")
    public List<EmployeeDTO> listEmployees(Principal principal) {

        AuthenticatedAccount actor = authenticatedAccount(principal);

        // Ưu tiên lấy danh sách theo phạm vi dữ liệu của tài khoản đã xác thực
        if (actor != null) {
            return employeeService.getAllEmployees(actor);
        }

        actorAccountId(principal);
        return employeeService.getAllEmployees();
    }

    // 2. Lay danh sach phan trang
    // Tam gioi han ADMIN cho den khi Service ho tro loc pham vi HR
    /**
     * Chức năng: Lấy danh sách nhân viên có phân trang (GET /employees?page=...&size=...).
     * Đầu vào / Annotation: {@code @RequestParam page}, {@code size}, {@link Principal}; {@code @PreAuthorize} yêu cầu quyền đọc nhân sự.
     * Xử lý & Kết quả: Kiểm tra quyền đọc qua {@code accessService.requireReader(principal)} rồi gọi {@code employeeService.getEmployeesPage(page, size)}.
     */
    @GetMapping(params = { "page" })
    @PreAuthorize("@departmentHeadAccessService.canReadPersonnel(authentication)")
    public Page<EmployeeDTO> getEmployeesPage(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Principal principal) {

        accessService.requireReader(principal);

        return employeeService.getEmployeesPage(page, size);
    }

    // 3. Xem chi tiet nhan vien
    /**
     * Chức năng: Xem thông tin chi tiết một nhân viên theo ID (GET /employees/{id}).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@link Principal}; {@code @PreAuthorize} cho phép người có quyền đọc nhân sự hoặc chính nhân viên đó có quyền {@code SELF_READ}.
     * Xử lý & Kết quả: Nếu có {@link AuthenticatedAccount} thì gọi {@code employeeService.getEmployeeById(id, actor)} để kiểm tra phạm vi, ngược lại gọi bản mặc định sau khi xác thực tài khoản.
     */
    @GetMapping("/{id}")
    @PreAuthorize("@departmentHeadAccessService.canReadPersonnel(authentication)"
            + " or (hasAuthority('SELF_READ') and #id == authentication.principal.employeeId())")
    public EmployeeDTO getEmployeeDetails(
            @PathVariable Long id,
            Principal principal) {

        AuthenticatedAccount actor = authenticatedAccount(principal);

        // Áp dụng kiểm tra phạm vi đọc hồ sơ theo tài khoản đang đăng nhập nếu có
        if (actor != null) {
            return employeeService.getEmployeeById(id, actor);
        }

        actorAccountId(principal);
        return employeeService.getEmployeeById(id);
    }

    // 4. Tao nhan vien moi va ghi audit
    /**
     * Chức năng: Tạo hồ sơ nhân viên mới (POST /employees).
     * Đầu vào / Annotation: {@code @Valid @RequestBody} kiểm tra dữ liệu {@link EmployeeRequestDTO}; {@code @ResponseStatus(HttpStatus.CREATED)} trả HTTP 201; {@code @PreAuthorize} yêu cầu role ADMIN/HR và quyền {@code EMPLOYEE_MANAGE}.
     * Xử lý & Kết quả: Gọi {@code creationAudit.create(...)} để lưu nhân viên mới kèm nhật ký kiểm toán và trả về {@link EmployeeDTO}.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('EMPLOYEE_MANAGE')")
    public EmployeeDTO createEmployee(
            @Valid @RequestBody EmployeeRequestDTO requestDTO,
            Principal principal) {

        return creationAudit.create(
                requestDTO,
                actorAccountId(principal));
    }

    // 5. Cap nhat nhan vien va ghi audit
    /**
     * Chức năng: Cập nhật thông tin hồ sơ nhân viên theo ID (PUT /employees/{id}).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @Valid @RequestBody} nhận {@link EmployeeUpdateRequestDTO}, {@link Principal}; {@code @PreAuthorize} yêu cầu ADMIN/HR có quyền {@code EMPLOYEE_MANAGE}.
     * Xử lý & Kết quả: Gọi {@code creationAudit.update(...)} để cập nhật hồ sơ, ghi audit và trả về {@link EmployeeDTO}.
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('EMPLOYEE_MANAGE')")
    public EmployeeDTO replaceEmployee(
            @PathVariable Long id,
            @Valid @RequestBody EmployeeUpdateRequestDTO requestDTO,
            Principal principal) {

        return creationAudit.update(
                id,
                requestDTO,
                actorAccountId(principal));
    }

    // 6. Xu ly nhan vien nghi viec
    /**
     * Chức năng: Xử lý cho nhân viên nghỉ việc theo ID (DELETE /employees/{id}).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@link Principal}; {@code @PreAuthorize} giới hạn cho ADMIN/HR có quyền {@code EMPLOYEE_MANAGE}; trả về chuỗi UTF-8.
     * Xử lý & Kết quả: Gọi {@code terminationAudit.terminateIfActive(id, ...)} để chuyển trạng thái nghỉ việc kèm audit và trả về thông báo xác nhận.
     */
    @DeleteMapping(value = "/{id}", produces = "text/plain;charset=UTF-8")
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('EMPLOYEE_MANAGE')")
    public String terminateEmployee(
            @PathVariable Long id,
            Principal principal) {

        terminationAudit.terminateIfActive(
                id,
                actorAccountId(principal));

        return "Đã xử lý nghỉ việc cho nhân viên có ID: " + id;
    }

    // 7. Tim kiem nhan vien
    // Tam gioi han ADMIN de tranh HR xem nhan vien ngoai pham vi
    /**
     * Chức năng: Tìm kiếm và lọc nhân viên theo nhiều tiêu chí có phân trang (GET /employees/search).
     * Đầu vào / Annotation: Các {@code @RequestParam} tùy chọn ({@code keyword}, {@code status}, {@code departmentId}, {@code positionId}, {@code employeeId}), phân trang ({@code page}, {@code size}), {@link Principal}; {@code @PreAuthorize} yêu cầu quyền đọc nhân sự.
     * Xử lý & Kết quả: Xác thực quyền đọc qua {@code accessService.requireReader(principal)}, phân nhánh gọi {@code employeeService.searchEmployees(...)} theo việc có truyền {@code employeeId} hay không.
     */
    @GetMapping("/search")
    @PreAuthorize("@departmentHeadAccessService.canReadPersonnel(authentication)")
    public Page<EmployeeDTO> searchEmployees(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) EmploymentStatus status,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long positionId,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Principal principal) {

        accessService.requireReader(principal);

        // Nếu không lọc theo employeeId cụ thể thì gọi hàm tìm kiếm chuẩn 6 tham số để giữ tương thích
        if (employeeId == null) {
            return employeeService.searchEmployees(keyword, status, departmentId, positionId, page, size);
        }
        return employeeService.searchEmployees(
                keyword,
                status,
                departmentId,
                positionId,
                employeeId,
                page,
                size);
    }

    /**
     * Chức năng: Hàm overload nội bộ hỗ trợ tìm kiếm nhân viên không cần truyền {@code employeeId}.
     * Đầu vào / Annotation: {@code @PreAuthorize} kiểm tra quyền đọc nhân sự qua {@code departmentHeadAccessService.canReadPersonnel(authentication)}.
     * Xử lý & Kết quả: Ủy quyền sang hàm {@code searchEmployees} đầy đủ tham số với {@code employeeId = null}.
     */
    @PreAuthorize("@departmentHeadAccessService.canReadPersonnel(authentication)")
    public Page<EmployeeDTO> searchEmployees(String keyword, EmploymentStatus status, Long departmentId,
            Long positionId, int page, int size, Principal principal) {
        return searchEmployees(keyword, status, departmentId, positionId, null, page, size, principal);
    }

    // 8. Giu cac phuong thuc Java cu cua Nhi

    /**
     * Chức năng: Phương thức Java nội bộ (legacy) lấy toàn bộ danh sách nhân viên theo {@link Authentication}.
     * Đầu vào / Annotation: {@code @PreAuthorize} yêu cầu ADMIN/HR và quyền {@code EMPLOYEE_MANAGE}.
     * Xử lý & Kết quả: Ép kiểu principal sang {@link AuthenticatedAccount} và gọi {@code employeeService.getAllEmployees(...)}.
     */
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('EMPLOYEE_MANAGE')")
    public List<EmployeeDTO> getAllEmployees(Authentication authentication) {
        return employeeService.getAllEmployees(
                (AuthenticatedAccount) authentication.getPrincipal());
    }

    /**
     * Chức năng: Phương thức Java nội bộ (legacy) lấy chi tiết một nhân viên theo ID và {@link Authentication}.
     * Đầu vào / Annotation: {@code @PreAuthorize} cho phép ADMIN/HR có quyền {@code EMPLOYEE_MANAGE} hoặc chính nhân viên có {@code SELF_READ}.
     * Xử lý & Kết quả: Gọi {@code employeeService.getEmployeeById(id, ...)} với tài khoản đang đăng nhập.
     */
    @PreAuthorize("(hasAnyRole('ADMIN','HR') and hasAuthority('EMPLOYEE_MANAGE'))"
            + " or (hasAuthority('SELF_READ') and #id == authentication.principal.employeeId())")
    public EmployeeDTO getEmployee(
            Long id,
            Authentication authentication) {

        return employeeService.getEmployeeById(
                id,
                (AuthenticatedAccount) authentication.getPrincipal());
    }

    /**
     * Chức năng: Phương thức Java nội bộ (legacy) thêm nhân viên mới lấy tài khoản thao tác từ SecurityContext.
     * Đầu vào / Annotation: {@code @PreAuthorize} yêu cầu ADMIN/HR và quyền {@code EMPLOYEE_MANAGE}.
     * Xử lý & Kết quả: Gọi {@code creationAudit.create(requestDTO, currentActorAccountId())}.
     */
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('EMPLOYEE_MANAGE')")
    public EmployeeDTO addEmployee(EmployeeRequestDTO requestDTO) {
        return creationAudit.create(
                requestDTO,
                currentActorAccountId());
    }

    /**
     * Chức năng: Phương thức Java nội bộ (legacy) cập nhật nhân viên từ {@link EmployeeRequestDTO}.
     * Đầu vào / Annotation: {@code @PreAuthorize} yêu cầu ADMIN/HR và quyền {@code EMPLOYEE_MANAGE}.
     * Xử lý & Kết quả: Chuyển đổi DTO sang {@link EmployeeUpdateRequestDTO} qua {@code toUpdateRequest} rồi gọi {@code creationAudit.update(...)}.
     */
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('EMPLOYEE_MANAGE')")
    public EmployeeDTO updateEmployee(
            Long id,
            EmployeeRequestDTO requestDTO) {

        return creationAudit.update(
                id,
                toUpdateRequest(requestDTO),
                currentActorAccountId());
    }

    /**
     * Chức năng: Phương thức Java nội bộ (legacy) xử lý nhân viên nghỉ việc theo ID.
     * Đầu vào / Annotation: {@code @PreAuthorize} yêu cầu ADMIN/HR và quyền {@code EMPLOYEE_MANAGE}.
     * Xử lý & Kết quả: Gọi {@code terminationAudit.terminateIfActive(id, currentActorAccountId())} và trả về chuỗi thông báo.
     */
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('EMPLOYEE_MANAGE')")
    public String deleteEmployee(Long id) {

        terminationAudit.terminateIfActive(
                id,
                currentActorAccountId());

        return "Đã xử lý nghỉ việc cho nhân viên có ID: " + id;
    }

    // 9. Chuyen DTO cu sang DTO cap nhat moi

    /**
     * Chức năng: Chuyển đổi dữ liệu từ {@link EmployeeRequestDTO} cũ sang {@link EmployeeUpdateRequestDTO} mới.
     * Đầu vào / Annotation: {@code request} chứa thông tin cá nhân nhân viên cần cập nhật.
     * Xử lý & Kết quả: Trả về {@code null} nếu đầu vào rỗng, ngược lại sao chép các trường thông tin cơ bản sang DTO cập nhật.
     */
    private EmployeeUpdateRequestDTO toUpdateRequest(
            EmployeeRequestDTO request) {

        // Tránh NullPointerException khi hàm legacy truyền vào DTO null
        if (request == null) {
            return null;
        }

        EmployeeUpdateRequestDTO update = new EmployeeUpdateRequestDTO();

        update.setFullName(request.getFullName());
        update.setBirthDate(request.getBirthDate());
        update.setEmail(request.getEmail());
        update.setPhone(request.getPhone());
        update.setIdentityNumber(request.getIdentityNumber());
        update.setAddress(request.getAddress());

        return update;
    }

    // 10. Xac dinh tai khoan dang nhap

    /**
     * Chức năng: Lấy ID tài khoản đang thực hiện thao tác từ {@link SecurityContextHolder}.
     * Đầu vào / Annotation: Không có tham số đầu vào.
     * Xử lý & Kết quả: Ủy quyền cho {@code actorAccountId(...)} để trích xuất {@code accountId}.
     */
    private Long currentActorAccountId() {
        return actorAccountId(
                SecurityContextHolder.getContext().getAuthentication());
    }

    /**
     * Chức năng: Xác định {@code accountId} của người thao tác từ {@link Principal}.
     * Đầu vào / Annotation: {@code principal} đại diện cho phiên đăng nhập hiện tại.
     * Xử lý & Kết quả: Nếu là {@link AuthenticatedAccount} thì lấy trực tiếp {@code actor.accountId()}, ngược lại kiểm tra và lấy ID qua {@code accessService.requireManager(principal)}.
     */
    private Long actorAccountId(Principal principal) {

        AuthenticatedAccount actor = authenticatedAccount(principal);

        // Fallback về accessService.requireManager khi Principal không phải AuthenticatedAccount (ví dụ trong unit test)
        return actor == null
                ? accessService.requireManager(principal)
                : actor.accountId();
    }

    /**
     * Chức năng: Trích xuất đối tượng {@link AuthenticatedAccount} từ {@link Principal} nếu phiên đã xác thực hợp lệ.
     * Đầu vào / Annotation: {@code principal} của Spring Security.
     * Xử lý & Kết quả: Trả về {@link AuthenticatedAccount} khi xác thực thành công, hoặc {@code null} nếu không khớp kiểu.
     */
    private AuthenticatedAccount authenticatedAccount(Principal principal) {

        // Chỉ chấp nhận principal khi Authentication đã được xác thực và chứa đúng AuthenticatedAccount
        if (principal instanceof Authentication authentication
                && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AuthenticatedAccount actor) {

            return actor;
        }

        return null;
    }
}
