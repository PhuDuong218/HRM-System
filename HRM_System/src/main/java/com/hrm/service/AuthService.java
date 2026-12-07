
package com.hrm.service;

import com.hrm.dto.ChangePasswordRequest;
import com.hrm.dto.CurrentUserResponse;
import com.hrm.dto.LoginRequest;
import com.hrm.dto.LoginResponse;
import com.hrm.dto.ResetPasswordRequest;
import com.hrm.enums.EmploymentStatus;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.model.Account;
import com.hrm.model.AuditLog;
import com.hrm.repository.AccountRepository;
import com.hrm.repository.AuditLogRepository;
import com.hrm.repository.EmployeeAssignmentRepository;
import com.hrm.repository.EmployeeRepository;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.security.JwtService;

import jakarta.transaction.Transactional;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Service xử lý nghiệp vụ xác thực người dùng, quản lý phiên JWT (API và Web),
 * truy xuất hồ sơ người dùng hiện tại, đăng xuất và đổi/đặt lại mật khẩu.
 */
@Service
public class AuthService {

    private final AccountRepository accountRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeAssignmentRepository assignmentRepository;
    private final AuditLogRepository auditLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    /**
     * Khởi tạo AuthService với các repository tài khoản/nhân sự/audit cùng bộ mã hóa mật khẩu và dịch vụ JWT.
     */
    public AuthService(
            AccountRepository accountRepository,
            EmployeeRepository employeeRepository,
            EmployeeAssignmentRepository assignmentRepository,
            AuditLogRepository auditLogRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {

        this.accountRepository = accountRepository;
        this.employeeRepository = employeeRepository;
        this.assignmentRepository = assignmentRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /**
     * Chức năng: Đăng nhập lấy JWT cho phiên gọi API tiêu chuẩn.
     * Đầu vào: LoginRequest chứa tên đăng nhập và mật khẩu.
     * Xử lý & Kết quả: Ủy quyền cho hàm login nội bộ với webSession = false, trả về LoginResponse.
     */
    public LoginResponse login(LoginRequest request) {
        return login(request, false);
    }

    /**
     * Chức năng: Đăng nhập lấy JWT cho phiên giao diện Web (áp dụng thời gian chờ nhàn rỗi web).
     * Đầu vào: LoginRequest chứa tên đăng nhập và mật khẩu.
     * Xử lý & Kết quả: Ủy quyền cho hàm login nội bộ với webSession = true, trả về LoginResponse.
     */
    public LoginResponse loginWeb(LoginRequest request) {
        return login(request, true);
    }

    /**
     * Chức năng: Xác thực thông tin đăng nhập và phát hành JWT phù hợp loại phiên.
     * Đầu vào: LoginRequest và cờ webSession phân biệt phiên web hay API.
     * Xử lý & Kết quả: Kiểm tra tài khoản tồn tại, đang hoạt động, nhân viên đang làm việc và khớp mật khẩu;
     * phát hành token qua JwtService và trả về LoginResponse.
     */
    private LoginResponse login(LoginRequest request, boolean webSession) {
        Account account = accountRepository.findByUsername(request.username())
                .orElseThrow(() -> new BadCredentialsException(
                        "Tên đăng nhập hoặc mật khẩu không đúng"));

        // Chỉ cho phép đăng nhập khi tài khoản đang mở, nhân viên ở trạng thái ĐANG LÀM và đúng mật khẩu
        if (!account.isActive()
                || !employeeRepository.existsByEmployeeIdAndEmploymentStatus(
                        account.getEmployeeId(),
                        EmploymentStatus.DANG_LAM)
                || !passwordEncoder.matches(
                        request.password(),
                        account.getPasswordHash())) {

            throw new BadCredentialsException(
                    "Tên đăng nhập hoặc mật khẩu không đúng");
        }

        String token = webSession ? jwtService.issueWeb(
                account.getAccountId(), account.getEmployeeId(), account.getUsername(),
                account.getRole().getRoleCode(), account.getTokenVersion()) : jwtService.issue(
                account.getAccountId(),
                account.getEmployeeId(),
                account.getUsername(),
                account.getRole().getRoleCode(),
                account.getTokenVersion());

        return new LoginResponse(
                token,
                "Bearer",
                webSession ? jwtService.getWebIdleSeconds() : jwtService.getExpirationSeconds());
    }

    /**
     * Chức năng: Gia hạn (refresh) JWT cho phiên đăng nhập Web đang hoạt động.
     * Đầu vào: Thông tin tài khoản đã xác thực (AuthenticatedAccount) và chuỗi JWT hiện tại.
     * Xử lý & Kết quả: Giải mã và xác minh cờ web_session, token_version, account_id trùng khớp trước khi cấp token mới.
     */
    public LoginResponse refreshWeb(AuthenticatedAccount account, String token) {
        io.jsonwebtoken.Claims claims;
        try {
            claims = jwtService.parse(token);
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException ex) {
            throw new BadCredentialsException("Phiên đăng nhập không hợp lệ", ex);
        }
        Integer version = claims.get("token_version", Integer.class);
        Long accountId = claims.get("account_id", Long.class);
        // Từ chối gia hạn nếu không phải token web session hoặc token không thuộc về tài khoản hiện tại
        if (!Boolean.TRUE.equals(claims.get("web_session", Boolean.class)) || version == null
                || !account.accountId().equals(accountId)) {
            throw new BadCredentialsException("Phiên đăng nhập không hợp lệ");
        }
        String refreshed = jwtService.issueWeb(account.accountId(), account.employeeId(),
                account.username(), account.roleCode(), version);
        return new LoginResponse(refreshed, "Bearer", jwtService.getWebIdleSeconds());
    }

    /**
     * Chức năng: Lấy thông tin cá nhân và vị trí công tác hiện tại của người dùng đang đăng nhập.
     * Đầu vào: AuthenticatedAccount trích từ SecurityContext.
     * Xử lý & Kết quả: Truy vấn EmployeeRepository và EmployeeAssignmentRepository, trả về CurrentUserResponse.
     */
    public CurrentUserResponse currentUser(AuthenticatedAccount account) {
        var employee = employeeRepository.findById(account.employeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên của tài khoản"));
        var assignments = assignmentRepository.findCurrentAssignments(account.employeeId());
        // Chỉ gắn tên phòng ban/chức vụ khi nhân viên có duy nhất một phân công hiện hành rõ ràng
        var assignment = assignments.size() == 1 ? assignments.get(0) : null;
        return new CurrentUserResponse(
                account.username(), account.roleCode(), employee.getEmployeeCode(), employee.getFullName(),
                employee.getBirthDate(), employee.getEmail(), employee.getPhone(), employee.getAddress(), employee.getIdentityNumber(),
                employee.getHireDate(), employee.getEmploymentStatus() == null ? null : employee.getEmploymentStatus().name(),
                assignment == null ? null : assignment.getDepartment().getDepartmentName(),
                assignment == null ? null : assignment.getPosition().getPositionName());
    }

    /**
     * Chức năng: Đăng xuất và vô hiệu hóa toàn bộ JWT đã cấp trước đó của tài khoản.
     * Annotation: @Transactional đảm bảo thao tác khóa bản ghi và cập nhật tokenVersion diễn ra nguyên tử.
     * Xử lý & Kết quả: Khóa bản ghi qua findByIdForUpdate, tăng tokenVersion và lưu ngay xuống DB.
     */
    @Transactional
    public void logout(Long accountId) {
        // Serialize revocations and verify persistence through the versioned entity,
        // rather than relying on a driver's bulk-update affected-row count.
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new BadCredentialsException("Phiên đăng nhập không hợp lệ"));
        account.revokeTokens();
        account.setUpdatedAt(java.time.LocalDateTime.now(java.time.ZoneOffset.UTC));
        accountRepository.saveAndFlush(account);
    }

    /**
     * Chức năng: Đổi mật khẩu cho chính tài khoản đang đăng nhập.
     * Annotation: @Transactional đảm bảo cập nhật mật khẩu và ghi audit trong cùng một giao dịch.
     * Xử lý & Kết quả: Xác minh tài khoản hoạt động, kiểm tra mật khẩu mới, đối chiếu mật khẩu cũ rồi cập nhật và ghi audit PASSWORD_CHANGED.
     */
    @Transactional
    public void changePassword(
            Long accountId,
            ChangePasswordRequest request) {

        Account account = getActiveAccount(accountId);

        validateNewPassword(
                request.newPassword(),
                request.confirmPassword());

        if (!passwordEncoder.matches(
                request.currentPassword(),
                account.getPasswordHash())) {

            throw new IllegalArgumentException(
                    "Mật khẩu hiện tại không đúng");
        }

        if (passwordEncoder.matches(
                request.newPassword(),
                account.getPasswordHash())) {

            throw new IllegalArgumentException(
                    "Mật khẩu mới phải khác mật khẩu hiện tại");
        }

        updatePassword(
                accountId,
                accountId,
                request.newPassword(),
                "PASSWORD_CHANGED");
    }

    /**
     * Chức năng: Cho phép ADMIN đặt lại mật khẩu cho một tài khoản khác.
     * Annotation: @Transactional đảm bảo cập nhật mật khẩu và lưu nhật ký bảo mật đồng bộ.
     * Xử lý & Kết quả: Kiểm tra quyền ADMIN, chặn tự reset chính mình, xác thực tài khoản đích và cập nhật kèm audit PASSWORD_RESET.
     */
    @Transactional
    public void resetPassword(
            Long actorAccountId,
            Long targetAccountId,
            ResetPasswordRequest request) {

        Account actor = getActiveAccount(actorAccountId);

        // Bảo vệ nghiệp vụ: chỉ vai trò ADMIN mới được đặt lại mật khẩu cho tài khoản khác
        if (!"ADMIN".equals(actor.getRole().getRoleCode())) {
            throw new AccessDeniedException(
                    "Chỉ ADMIN được reset mật khẩu tài khoản khác");
        }

        // Không cho phép ADMIN dùng chức năng reset cho chính tài khoản của mình
        if (actorAccountId.equals(targetAccountId)) {
            throw new IllegalArgumentException(
                    "Dùng chức năng đổi mật khẩu cho tài khoản của chính mình");
        }

        getActiveAccount(targetAccountId);

        validateNewPassword(
                request.newPassword(),
                request.confirmPassword());

        updatePassword(
                actorAccountId,
                targetAccountId,
                request.newPassword(),
                "PASSWORD_RESET");
    }

    /**
     * Chức năng: Hàm dùng chung để băm mật khẩu mới, cập nhật DB và ghi nhận nhật ký audit.
     * Đầu vào: ID người thực hiện, ID tài khoản đích, mật khẩu thô và mã hành động audit.
     * Xử lý & Kết quả: Tăng tokenVersion để thu hồi phiên cũ và lưu AuditLog vào bảng accounts.
     */
    private void updatePassword(
            Long actorAccountId,
            Long targetAccountId,
            String rawPassword,
            String action) {

        String passwordHash = passwordEncoder.encode(rawPassword);

        // Cập nhật mật khẩu đồng thời tăng token_version để ép các phiên cũ đăng nhập lại
        if (accountRepository.updatePasswordAndIncrementTokenVersion(
                targetAccountId, passwordHash) != 1) {

            throw new IllegalStateException(
                    "Không thể cập nhật mật khẩu");
        }

        auditLogRepository.save(new AuditLog(
                actorAccountId,
                action,
                "accounts",
                targetAccountId,
                "Password security operation"));
    }

    /**
     * Chức năng: Lấy tài khoản và xác minh tài khoản cùng nhân viên liên kết đều đang ở trạng thái hoạt động.
     * Đầu vào: accountId cần kiểm tra.
     * Kết quả: Trả về thực thể Account hợp lệ hoặc ném AccessDeniedException nếu bị khóa/nghỉ việc.
     */
    private Account getActiveAccount(Long accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Tài khoản không tồn tại"));

        if (!account.isActive()
                || !employeeRepository.existsByEmployeeIdAndEmploymentStatus(
                        account.getEmployeeId(),
                        EmploymentStatus.DANG_LAM)) {

            throw new AccessDeniedException(
                    "Tài khoản đã bị khóa hoặc nhân viên không còn làm việc");
        }

        return account;
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ của mật khẩu mới trước khi mã hóa.
     * Đầu vào: Mật khẩu mới và chuỗi xác nhận mật khẩu.
     * Xử lý & Kết quả: Chặn mật khẩu vượt quá 72 byte UTF-8 (giới hạn BCrypt) và kiểm tra khớp mật khẩu xác nhận.
     */
    private void validateNewPassword(
            String newPassword,
            String confirmPassword) {

        // Giới hạn 72 byte UTF-8 để tránh thuật toán BCrypt tự cắt bớt phần đuôi mật khẩu
        if (newPassword.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Mật khẩu không được vượt quá 72 byte UTF-8");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new IllegalArgumentException(
                    "Mật khẩu mới và xác nhận mật khẩu không khớp");
        }
    }
}
