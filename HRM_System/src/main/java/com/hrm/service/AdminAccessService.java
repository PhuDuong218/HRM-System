package com.hrm.service;

import com.hrm.dto.AdminAccessDTOs.*;
import com.hrm.dto.PageResponse;
import com.hrm.enums.EmploymentStatus;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.model.*;
import com.hrm.repository.*;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.util.PagingUtils;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service quản trị tài khoản, vai trò (Role) và quyền hạn (Permission) dành riêng cho Quản trị viên hệ thống.
 * Đánh dấu @Service, @Transactional(readOnly = true) mặc định chỉ đọc, và @PreAuthorize yêu cầu vai trò ADMIN kèm quyền ACCOUNT_MANAGE.
 */
@Service
@Transactional(readOnly = true)
@PreAuthorize("hasRole('ADMIN') and hasAuthority('ACCOUNT_MANAGE')")
public class AdminAccessService {
    private static final Set<String> SYSTEM_ROLES = Set.of("ADMIN", "HR", "EMPLOYEE");
    @org.springframework.beans.factory.annotation.Autowired(required=false) private org.springframework.jdbc.core.JdbcTemplate headDb;
    @org.springframework.beans.factory.annotation.Autowired private DepartmentHeadService departmentHeads;
    private final AccountRepository accounts;
    private final EmployeeRepository employees;
    private final RoleRepository roles;
    private final PermissionRepository permissions;
    private final AuditLogRepository audits;
    private final PasswordEncoder encoder;
    private final HrDepartmentScopeService hrScopes;

    /**
     * Chức năng: Khởi tạo AdminAccessService với các repository tài khoản, nhân sự, phân quyền, nhật ký kiểm toán và dịch vụ phạm vi HR.
     * Đầu vào: accounts, employees, roles, permissions, audits, encoder (PasswordEncoder), hrScopes (HrDepartmentScopeService).
     * Xử lý & Kết quả: Lưu các dependency cần thiết cho quản trị truy cập.
     */
    public AdminAccessService(AccountRepository accounts, EmployeeRepository employees, RoleRepository roles,
            PermissionRepository permissions, AuditLogRepository audits, PasswordEncoder encoder,
            HrDepartmentScopeService hrScopes) {
        this.accounts = accounts;
        this.employees = employees;
        this.roles = roles;
        this.permissions = permissions;
        this.audits = audits;
        this.encoder = encoder;
        this.hrScopes = hrScopes;
    }

    /**
     * Chức năng: Tìm kiếm và phân trang danh sách tài khoản (hàm nạp chồng mặc định không lọc riêng trưởng phòng).
     * Đầu vào: page, size, keyword, active, roleId.
     * Xử lý & Kết quả: Gọi hàm accounts(..., departmentHead = false) và trả về PageResponse<AccountView>.
     */
    public PageResponse<AccountView> accounts(int page, int size, String keyword, Boolean active, Long roleId) {
        return accounts(page,size,keyword,active,roleId,false);
    }
    /**
     * Chức năng: Tìm kiếm và phân trang danh sách tài khoản theo từ khóa, trạng thái hoạt động, vai trò hoặc lọc theo trưởng phòng đương nhiệm.
     * Đầu vào: page, size, keyword (tối đa 100 ký tự), active, roleId, departmentHead.
     * Xử lý & Kết quả: Escape ký tự đại diện LIKE, truy vấn AccountRepository (searchDepartmentHeads hoặc search), tải kèm thông tin nhân viên và cờ trưởng phòng, trả về PageResponse<AccountView>.
     */
    public PageResponse<AccountView> accounts(int page,int size,String keyword,Boolean active,Long roleId,boolean departmentHead) {
        if (roleId != null && roleId < 1) throw new IllegalArgumentException("roleId phải lớn hơn 0");
        String term = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        if (term.length() > 100) throw new IllegalArgumentException("Từ khóa tối đa 100 ký tự");
        // Escape các ký tự đặc biệt của SQL LIKE để tìm kiếm chính xác theo tiền tố
        String pattern = term.isEmpty() ? "" : "%" + term.replace("!", "!!").replace("%", "!%")
                .replace("_", "!_").replace("[", "![") + "%";
        var paging=PagingUtils.create(page,size,Sort.by("accountId"));
        var result = departmentHead?accounts.searchDepartmentHeads(pattern,active,java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")),paging):accounts.search(pattern,active,roleId,paging);
        // Fetch employee labels in one query for the whole page.
        Map<Long, Employee> labels = new HashMap<>();
        employees.findAllById(result.stream().map(Account::getEmployeeId).toList())
                .forEach(e -> labels.put(e.getEmployeeId(), e));
        var heads=currentHeadIds();
        return new PageResponse<>(result.stream().map(a -> view(a, labels.get(a.getEmployeeId()),heads.contains(a.getEmployeeId()))).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    /**
     * Chức năng: Lấy thông tin hiển thị chi tiết của một tài khoản theo ID.
     * Đầu vào: id (ID tài khoản).
     * Xử lý & Kết quả: Tìm tài khoản qua accountEntity(id) và ánh xạ sang AccountView.
     */
    public AccountView account(long id) { return view(accountEntity(id)); }

    /**
     * Chức năng: Lấy thông tin liên hệ (email, số điện thoại) của nhân viên gắn với tài khoản.
     * Đầu vào: id (ID tài khoản).
     * Xử lý & Kết quả: Truy vấn Account và Employee tương ứng; trả về AccountContact hoặc ném ResourceNotFoundException nếu không thấy nhân viên.
     */
    public AccountContact accountContact(long id) {
        Account account = accountEntity(id);
        Employee employee = employees.findById(account.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên"));
        return new AccountContact(employee.getEmail(), employee.getPhone());
    }

    /**
     * Chức năng: Liệt kê danh sách nhân viên đang làm việc nhưng chưa được cấp tài khoản để ADMIN chọn tạo mới.
     * Đầu vào: keyword (từ khóa tìm kiếm), page, size.
     * Xử lý & Kết quả: Gọi employees.findWithoutAccount với trạng thái DANG_LAM và trả về PageResponse<EligibleEmployee>.
     */
    public PageResponse<EligibleEmployee> eligibleEmployees(String keyword, int page, int size) {
        String term = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        if (term.length() > 100) throw new IllegalArgumentException("Từ khóa tối đa 100 ký tự");
        String pattern = "%" + term.replace("!", "!!").replace("%", "!%")
                .replace("_", "!_").replace("[", "![") + "%";
        var result = employees.findWithoutAccount(pattern, EmploymentStatus.DANG_LAM,
                PagingUtils.create(page, size, Sort.by("employeeCode").and(Sort.by("employeeId"))));
        return new PageResponse<>(result.stream().map(e -> new EligibleEmployee(
                e.getEmployeeId(), e.getEmployeeCode(), e.getFullName())).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    /**
     * Chức năng: Tạo tài khoản đăng nhập mới cho một nhân viên đang làm việc.
     * Đầu vào: @Transactional; actor (ADMIN thực hiện), request (CreateAccount chứa employeeId, roleId, username, password).
     * Xử lý & Kết quả: Xác thực quyền ghi qua adminWrite, khóa nhân viên, kiểm tra trạng thái DANG_LAM, chống trùng nhân viên/username, kiểm tra giới hạn 72 byte BCrypt, chặn cấp thêm ADMIN, mã hóa mật khẩu, lưu và ghi audit ACCOUNT_CREATED.
     */
    @Transactional
    public AccountView createAccount(AuthenticatedAccount actor, CreateAccount request) {
        adminWrite(actor);
        var employee = employees.findByIdForUpdate(request.employeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên"));
        // Chỉ nhân viên đang làm việc và chưa có tài khoản mới được cấp tài khoản
        if (employee.getEmploymentStatus() != EmploymentStatus.DANG_LAM)
            throw new IllegalArgumentException("Chỉ tạo tài khoản cho nhân viên đang làm việc");
        if (accounts.existsByEmployeeId(request.employeeId())) conflict("Nhân viên đã có tài khoản");
        uniqueUsername(request.username(), 0L);
        if (!request.password().equals(request.confirmPassword()))
            throw new IllegalArgumentException("Mật khẩu và xác nhận mật khẩu không khớp");
        // Thuật toán BCrypt chỉ xử lý tối đa 72 byte UTF-8 nên chặn sớm mật khẩu dài hơn
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72)
            throw new IllegalArgumentException("Mật khẩu không được vượt quá 72 byte UTF-8");
        Account account = new Account();
        account.setEmployeeId(request.employeeId());
        Role role = roleEntity(request.roleId());
        validateAdminRoleAssignment(null, role.getRoleCode());
        account.setRole(role);
        account.setUsername(request.username());
        account.setPasswordHash(encoder.encode(request.password()));
        account.setActive(request.active());
        var now = LocalDateTime.now(ZoneOffset.UTC);
        account.setCreatedAt(now);
        account.setUpdatedAt(now);
        account.setCreatedBy(actor.accountId());
        account.setUpdatedBy(actor.accountId());
        accounts.saveAndFlush(account);
        audit(actor, "ACCOUNT_CREATED", "accounts", account.getAccountId());
        return view(account, employee);
    }

    /**
     * Chức năng: Khóa hoặc mở khóa trạng thái hoạt động của một tài khoản (có kiểm soát xung đột optimistic theo expectedActive).
     * Đầu vào: @Transactional; actor (ADMIN thực hiện), id (ID tài khoản), request (ChangeAccountStatus).
     * Xử lý & Kết quả: Kiểm tra adminWrite, không cho tự khóa tài khoản đang đăng nhập, nếu mở khóa thì kiểm tra nhân viên phải đang làm việc, thu hồi token hiện tại, lưu và ghi audit ACCOUNT_UNLOCKED/ACCOUNT_LOCKED.
     */
    @Transactional
    public AccountView changeAccountStatus(AuthenticatedAccount actor, long id, ChangeAccountStatus request) {
        adminWrite(actor);
        Account account = accountEntity(id);
        // Kiểm tra trạng thái kỳ vọng để tránh ghi đè thao tác của quản trị viên khác
        if (account.isActive() != request.expectedActive()) conflict("Trạng thái tài khoản đã thay đổi. Vui lòng tải lại.");
        if (account.isActive() == request.active()) conflict("Tài khoản đã ở trạng thái yêu cầu.");
        // Chặn ADMIN tự khóa chính tài khoản đang thao tác
        if (actor.accountId().equals(id)) conflict("Không được tự khóa tài khoản đang sử dụng");
        if (request.active()) {
            var employee = employees.findByIdForUpdate(account.getEmployeeId())
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên"));
            // Không cho phép mở lại tài khoản nếu nhân viên đã nghỉ việc
            if (employee.getEmploymentStatus() != EmploymentStatus.DANG_LAM)
                conflict("Không thể mở tài khoản của nhân viên đã nghỉ việc");
        }
        account.setActive(request.active());
        account.revokeTokens();
        account.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
        account.setUpdatedBy(actor.accountId());
        accounts.saveAndFlush(account);
        audit(actor, request.active() ? "ACCOUNT_UNLOCKED" : "ACCOUNT_LOCKED", "accounts", id);
        return view(account);
    }

    /**
     * Chức năng: Chỉnh sửa thông tin định danh tài khoản (username, vai trò), thay đổi chức danh trưởng phòng hoặc phạm vi phòng ban phụ trách của HR.
     * Đầu vào: @Transactional; actor (ADMIN thực hiện), id (ID tài khoản), request (EditAccountIdentity).
     * Xử lý & Kết quả: Kiểm tra tách biệt thao tác đổi trưởng phòng và phân công HR, kiểm tra optimistic lock, không cho đổi vai trò hệ thống sang ADMIN thứ hai hoặc tự đổi vai trò bản thân, thu hồi token khi đổi danh tính, cập nhật qua DepartmentHeadService / HrDepartmentScopeService và ghi audit.
     */
    @Transactional
    public AccountView editAccountIdentity(AuthenticatedAccount actor, long id, EditAccountIdentity request) {
        adminWrite(actor);
        boolean scopeRequested = request.expectedDepartmentIds() != null || request.departmentIds() != null;
        boolean headRequested = request.headChange() != null;
        // Yêu cầu lưu thay đổi trưởng phòng tách riêng trước khi gán phạm vi phòng ban cho HR
        if (headRequested && scopeRequested)
            throw new IllegalArgumentException("Hãy lưu thay đổi trưởng phòng trước khi phân công phạm vi HR.");
        if (scopeRequested) hrScopes.lockAccountForUpdate(actor, id);
        Account account = accountEntity(id);
        if (!account.getUsername().equals(request.expectedUsername()) ||
                !account.getRole().getRoleId().equals(request.expectedRoleId()))
            conflict("Thông tin tài khoản đã thay đổi. Vui lòng tải lại.");
        Role role = roleEntity(request.roleId());
        if (!SYSTEM_ROLES.contains(role.getRoleCode())) conflict("Vai trò không được hỗ trợ.");
        validateAdminRoleAssignment(account.getRole().getRoleCode(), role.getRoleCode());
        // Không cho phép ADMIN tự đổi vai trò hoặc tự thay đổi chức danh trưởng phòng của chính mình
        if (actor.accountId().equals(id) && (headRequested || !account.getRole().getRoleId().equals(request.roleId())))
            conflict("Không được thay đổi vai trò tài khoản đang sử dụng.");
        uniqueUsername(request.username(), id);
        boolean identityChanged = !account.getUsername().equals(request.username()) || !account.getRole().getRoleId().equals(request.roleId());
        // Phạm vi quản lý phòng ban chỉ hợp lệ khi tài khoản mang vai trò HR
        if (scopeRequested && (!"HR".equals(role.getRoleCode()) || request.expectedDepartmentIds() == null || request.departmentIds() == null))
            throw new IllegalArgumentException("Phân công phòng ban chỉ áp dụng cho vai trò HR và cần đủ thông tin");
        if (!identityChanged && !scopeRequested && !headRequested)
            conflict("Thông tin tài khoản chưa thay đổi.");
        if (headRequested) departmentHeads.changeFromAccount(account.getEmployeeId(), request.headChange(), actor);
        if (identityChanged || headRequested) {
            account.setUsername(request.username());
            account.setRole(role);
            account.revokeTokens();
            account.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
            account.setUpdatedBy(actor.accountId());
            accounts.saveAndFlush(account);
        }
        if (scopeRequested) {
            hrScopes.replaceDepartments(actor, id, new com.hrm.dto.HrScopeDTOs.ReplaceDepartmentsRequest(
                    request.expectedDepartmentIds(), request.departmentIds(), "Quản trị viên cập nhật phạm vi khi sửa tài khoản"));
        }
        if (identityChanged) audit(actor, "ACCOUNT_UPDATED", "accounts", id);
        return view(account);
    }

    /**
     * Chức năng: Cập nhật đầy đủ username, vai trò và trạng thái hoạt động của một tài khoản.
     * Đầu vào: @Transactional; actor (ADMIN thực hiện), id (ID tài khoản), request (UpdateAccount).
     * Xử lý & Kết quả: Kiểm tra quyền adminWrite, chặn tạo ADMIN thứ hai, chặn tự khóa/tự đổi vai trò, khóa nhân viên khi kích hoạt lại, thu hồi token nếu thay đổi thông tin bảo mật, lưu DB và ghi audit ACCOUNT_UPDATED.
     */
    @Transactional
    public AccountView updateAccount(AuthenticatedAccount actor, long id, UpdateAccount request) {
        adminWrite(actor);
        Account account = accountEntity(id);
        Role role = roleEntity(request.roleId());
        validateAdminRoleAssignment(account.getRole().getRoleCode(), role.getRoleCode());
        // Ngăn ADMIN tự vô hiệu hóa hoặc tự hạ quyền tài khoản đang đăng nhập
        if (actor.accountId().equals(id)
                && (!request.active() || !account.getRole().getRoleId().equals(request.roleId())))
            conflict("Không được tự khóa hoặc thay đổi vai trò tài khoản đang sử dụng");
        if (request.active()) {
            // Use the same employee lock as termination to prevent reactivation races.
            var employee = employees.findByIdForUpdate(account.getEmployeeId())
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên"));
            if (employee.getEmploymentStatus() != EmploymentStatus.DANG_LAM)
                conflict("Không thể mở tài khoản của nhân viên đã nghỉ việc");
        }
        uniqueUsername(request.username(), id);
        boolean securityChanged = !account.getRole().getRoleId().equals(request.roleId())
                || account.isActive() != request.active() || !account.getUsername().equals(request.username());
        account.setRole(role);
        account.setUsername(request.username());
        account.setActive(request.active());
        if (securityChanged) account.revokeTokens();
        account.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
        account.setUpdatedBy(actor.accountId());
        accounts.saveAndFlush(account);
        audit(actor, "ACCOUNT_UPDATED", "accounts", id);
        return view(account);
    }

    /**
     * Chức năng: Vô hiệu hóa (xóa mềm) một tài khoản theo ID.
     * Đầu vào: @Transactional; actor (ADMIN thực hiện), id (ID tài khoản).
     * Xử lý & Kết quả: Kiểm tra adminWrite, chặn tự xóa chính mình, đặt active=false nếu đang bật, thu hồi token và ghi audit ACCOUNT_DEACTIVATED.
     */
    @Transactional
    public void deleteAccount(AuthenticatedAccount actor, long id) {
        adminWrite(actor);
        if (actor.accountId().equals(id)) conflict("Không được xóa tài khoản đang sử dụng");
        Account account = accountEntity(id);
        if (!account.isActive()) return;
        account.setActive(false);
        account.revokeTokens();
        account.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
        account.setUpdatedBy(actor.accountId());
        accounts.saveAndFlush(account);
        audit(actor, "ACCOUNT_DEACTIVATED", "accounts", id);
    }

    /**
     * Chức năng: Lấy danh sách tất cả các vai trò (Role) kèm danh sách quyền thuộc vai trò đó.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Truy vấn roles.findAll sắp xếp theo roleId và ánh xạ sang List<RoleView>.
     */
    public List<RoleView> roles() {
        return roles.findAll(Sort.by("roleId")).stream().map(this::roleView).toList();
    }
    /** ADMIN is provisioned initially; account management must never grant a second one. */
    /**
     * Chức năng: Bảo đảm hệ thống chỉ tồn tại duy nhất một tài khoản mang vai trò ADMIN.
     * Đầu vào: existingRole (mã vai trò hiện tại của tài khoản, null nếu tạo mới), requestedRole (mã vai trò muốn gán).
     * Xử lý & Kết quả: Ném ResponseStatusException 409 CONFLICT nếu cố gắng cấp mới vai trò ADMIN cho tài khoản không phải ADMIN.
     */
    static void validateAdminRoleAssignment(String existingRole, String requestedRole) {
        // Ràng buộc bảo mật: không cho phép phát sinh thêm tài khoản ADMIN thứ hai
        if ("ADMIN".equals(requestedRole) && !"ADMIN".equals(existingRole))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Hệ thống chỉ sử dụng một ADMIN. Không thể tạo thêm hoặc cấp ADMIN cho tài khoản khác. HR có thể quản lý nhiều phòng ban.");
    }
    /**
     * Chức năng: Lấy thông tin chi tiết một vai trò theo ID.
     * Đầu vào: id (ID vai trò).
     * Xử lý & Kết quả: Tìm Role qua roleEntity(id) và ánh xạ sang RoleView.
     */
    public RoleView role(long id) { return roleView(roleEntity(id)); }

    /**
     * Chức năng: Lấy danh sách toàn bộ quyền (Permission) trong hệ thống.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Truy vấn permissions.findAll sắp xếp theo permissionId và ánh xạ sang List<PermissionView>.
     */
    public List<PermissionView> permissions() {
        return permissions.findAll(Sort.by("permissionId")).stream().map(this::permissionView).toList();
    }
    /**
     * Chức năng: Lấy thông tin chi tiết một quyền theo ID.
     * Đầu vào: id (ID quyền).
     * Xử lý & Kết quả: Tìm Permission qua permissionEntity(id) và trả về PermissionView.
     */
    public PermissionView permission(long id) { return permissionView(permissionEntity(id)); }

    /**
     * Chức năng: Chỉnh sửa tên và mô tả của một quyền có kiểm soát xung đột dữ liệu (optimistic check).
     * Đầu vào: @Transactional; actor (ADMIN thực hiện), id (ID quyền), request (EditPermissionDetails).
     * Xử lý & Kết quả: Kiểm tra adminWrite, đối chiếu giá trị expected trước khi sửa, cập nhật tên/mô tả, lưu DB và ghi audit PERMISSION_UPDATED.
     */
    @Transactional
    public PermissionView editPermissionDetails(AuthenticatedAccount actor, long id, EditPermissionDetails request) {
        adminWrite(actor);
        Permission permission = permissionEntity(id);
        if (!Objects.equals(permission.getPermissionName(), request.expectedName()) ||
                !Objects.equals(permission.getDescription(), request.expectedDescription()))
            conflict("Thông tin quyền đã thay đổi. Vui lòng tải lại.");
        String name = request.permissionName().trim();
        if (Objects.equals(permission.getPermissionName(), name) && Objects.equals(permission.getDescription(), request.description()))
            conflict("Thông tin quyền chưa thay đổi.");
        permission.setPermissionName(name);
        permission.setDescription(request.description());
        permissions.saveAndFlush(permission);
        audit(actor, "PERMISSION_UPDATED", "permissions", id);
        return permissionView(permission);
    }

    /**
     * Chức năng: Cập nhật trực tiếp tên và mô tả của một quyền theo ID.
     * Đầu vào: @Transactional; actor (ADMIN thực hiện), id (ID quyền), request (UpdatePermission).
     * Xử lý & Kết quả: Xác thực quyền adminWrite, lưu thông tin quyền mới vào DB và ghi audit PERMISSION_UPDATED.
     */
    @Transactional
    public PermissionView updatePermission(AuthenticatedAccount actor, long id, UpdatePermission request) {
        adminWrite(actor);
        Permission permission = permissionEntity(id);
        permission.setPermissionName(request.permissionName().trim());
        permission.setDescription(request.description());
        permissions.saveAndFlush(permission);
        audit(actor, "PERMISSION_UPDATED", "permissions", id);
        return permissionView(permission);
    }

    /**
     * Chức năng: Xác thực lại quyền ghi quản trị từ DB và khóa hàng vai trò ADMIN để tránh xung đột phân quyền đồng thời.
     * Đầu vào: actor (thông tin tài khoản đang đăng nhập).
     * Xử lý & Kết quả: Khóa bản ghi ADMIN qua roles.findByCodeForUpdate, kiểm tra tài khoản còn active, đúng vai trò ADMIN, nhân viên đang làm việc và có quyền ACCOUNT_MANAGE; ném AccessDeniedException nếu không đạt.
     */
    private void adminWrite(AuthenticatedAccount actor) {
        // All writes lock the same existing system role before reading mutable authorization state.
        roles.findByCodeForUpdate("ADMIN").orElseThrow(() -> new AccessDeniedException("Thiếu vai trò ADMIN"));
        Account current = actor == null ? null : accounts.findById(actor.accountId()).orElse(null);
        // Xác minh lại trạng thái thực tế trong DB phòng trường hợp token cũ vẫn còn hiệu lực
        if (current == null || !current.isActive() || !"ADMIN".equals(current.getRole().getRoleCode())
                || !employees.existsByEmployeeIdAndEmploymentStatus(current.getEmployeeId(), EmploymentStatus.DANG_LAM)
                || !permissions.findCodesByRoleId(current.getRole().getRoleId()).contains("ACCOUNT_MANAGE"))
            throw new AccessDeniedException("Chỉ ADMIN đang hoạt động có quyền ACCOUNT_MANAGE được quản trị");
    }

    /**
     * Chức năng: Kiểm tra tên đăng nhập không trùng với bất kỳ tài khoản nào khác.
     * Đầu vào: username (tên đăng nhập cần kiểm tra), id (ID tài khoản hiện tại, 0 nếu tạo mới).
     * Xử lý & Kết quả: Truy vấn accounts.existsByUsernameIgnoreCaseAndAccountIdNot và ném lỗi 409 CONFLICT nếu đã tồn tại.
     */
    private void uniqueUsername(String username, long id) {
        if (accounts.existsByUsernameIgnoreCaseAndAccountIdNot(username, id)) conflict("Tên đăng nhập đã tồn tại");
    }
    /**
     * Chức năng: Tìm entity Account theo ID.
     * Đầu vào: id (ID tài khoản).
     * Xử lý & Kết quả: Gọi accounts.findById(id) hoặc ném ResourceNotFoundException nếu không có.
     */
    private Account accountEntity(long id) {
        return accounts.findById(id).orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản"));
    }
    /**
     * Chức năng: Tìm entity Role theo ID.
     * Đầu vào: id (ID vai trò).
     * Xử lý & Kết quả: Gọi roles.findById(id) hoặc ném ResourceNotFoundException nếu không có.
     */
    private Role roleEntity(long id) {
        return roles.findById(id).orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vai trò"));
    }
    /**
     * Chức năng: Tìm entity Permission theo ID.
     * Đầu vào: id (ID quyền).
     * Xử lý & Kết quả: Gọi permissions.findById(id) hoặc ném ResourceNotFoundException nếu không có.
     */
    private Permission permissionEntity(long id) {
        return permissions.findById(id).orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy quyền"));
    }
    /**
     * Chức năng: Tạo DTO AccountView từ entity Account bằng cách tự động tìm thêm thông tin Employee.
     * Đầu vào: a (entity Account).
     * Xử lý & Kết quả: Truy vấn nhân viên theo employeeId và gọi hàm view(Account, Employee).
     */
    private AccountView view(Account a) { return view(a, employees.findById(a.getEmployeeId()).orElse(null)); }
    /**
     * Chức năng: Truy vấn danh sách ID nhân viên đang giữ chức vụ trưởng phòng (TRUONG_PHONG) tại thời điểm hiện tại.
     * Đầu vào: Không có (sử dụng headDb JdbcTemplate nếu đã được tiêm).
     * Xử lý & Kết quả: Truy vấn SQL bảng employee_assignments kết hợp positions theo múi giờ Việt Nam và trả về Set<Long> mã nhân viên.
     */
    private Set<Long> currentHeadIds(){if(headDb==null)return Set.of();return new HashSet<>(headDb.queryForList("SELECT DISTINCT h.employee_id FROM dbo.employee_assignments h JOIN dbo.positions p ON p.position_id=h.position_id WHERE p.position_code='TRUONG_PHONG' AND h.effective_from<=CONVERT(date,SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time') AND (h.effective_to IS NULL OR h.effective_to>CONVERT(date,SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time'))",Long.class));}
    /**
     * Chức năng: Tạo DTO AccountView từ Account và Employee kèm tự động kiểm tra trạng thái trưởng phòng.
     * Đầu vào: a (Account), e (Employee).
     * Xử lý & Kết quả: Kiểm tra currentHeadIds() và gọi hàm view(Account, Employee, boolean).
     */
    private AccountView view(Account a, Employee e) {return view(a,e,currentHeadIds().contains(a.getEmployeeId()));}
    /**
     * Chức năng: Ánh xạ đầy đủ thông tin tài khoản, nhân viên, vai trò và cờ trưởng phòng sang DTO AccountView.
     * Đầu vào: a (Account), e (Employee), head (true nếu đang là trưởng phòng).
     * Xử lý & Kết quả: Trả về bản ghi AccountView.
     */
    private AccountView view(Account a, Employee e, boolean head) {
        return new AccountView(a.getAccountId(), a.getEmployeeId(), e == null ? null : e.getEmployeeCode(),
                e == null ? null : e.getFullName(), a.getRole().getRoleId(), a.getRole().getRoleCode(),
                a.getRole().getRoleName(), a.getUsername(), a.isActive(), a.getCreatedAt(), a.getUpdatedAt(),
                e == null ? null : e.getEmploymentStatus(), head);
    }
    /**
     * Chức năng: Chuyển đổi entity Permission sang DTO PermissionView.
     * Đầu vào: p (entity Permission).
     * Xử lý & Kết quả: Trả về PermissionView chứa ID, mã, tên và mô tả quyền.
     */
    private PermissionView permissionView(Permission p) {
        return new PermissionView(p.getPermissionId(), p.getPermissionCode(), p.getPermissionName(), p.getDescription());
    }
    /**
     * Chức năng: Chuyển đổi entity Role sang DTO RoleView kèm danh sách quyền đã sắp xếp theo permissionId.
     * Đầu vào: r (entity Role).
     * Xử lý & Kết quả: Trả về RoleView.
     */
    private RoleView roleView(Role r) {
        return new RoleView(r.getRoleId(), r.getRoleCode(), r.getRoleName(), r.getPermissions().stream()
                .sorted(Comparator.comparing(Permission::getPermissionId)).map(this::permissionView).toList());
    }
    /**
     * Chức năng: Ghi nhật ký kiểm toán (AuditLog) cho các thao tác quản trị tài khoản và phân quyền.
     * Đầu vào: actor (người thực hiện), action (mã hành động), table (tên bảng tác động), id (ID bản ghi).
     * Xử lý & Kết quả: Lưu bản ghi AuditLog mới thông qua AuditLogRepository.
     */
    private void audit(AuthenticatedAccount actor, String action, String table, Long id) {
        audits.save(new AuditLog(actor.accountId(), action, table, id, "Administrative access management"));
    }
    /**
     * Chức năng: Ném nhanh ngoại lệ xung đột nghiệp vụ HTTP 409 CONFLICT.
     * Đầu vào: message (thông điệp lỗi).
     * Xử lý & Kết quả: Ném ResponseStatusException với HttpStatus.CONFLICT.
     */
    private void conflict(String message) { throw new ResponseStatusException(HttpStatus.CONFLICT, message); }
}
