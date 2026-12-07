
package com.hrm.security;

import com.hrm.enums.EmploymentStatus;
import com.hrm.model.Account;
import com.hrm.repository.AccountRepository;
import com.hrm.repository.EmployeeRepository;
import com.hrm.repository.PermissionRepository;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bộ lọc xác thực JWT chạy một lần cho mỗi HTTP request (kế thừa OncePerRequestFilter).
 * - @Component: đăng ký làm Spring Bean để đưa vào SecurityFilterChain.
 * - Nhiệm vụ: đọc Bearer token từ header Authorization, giải mã JWT, kiểm tra trạng thái tài khoản/nhân viên (có cache ngắn hạn) và nạp quyền vào SecurityContextHolder.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** Thời gian sống của cache xác thực trong bộ nhớ (60 giây) để giảm tải truy vấn DB mỗi request. */
    private static final long AUTH_CACHE_TTL_MS = 60_000L;
    /** Bản ghi lưu tạm thông tin Principal, tập quyền, tokenVersion và thời điểm hết hạn cache. */
    private record CachedAuth(AuthenticatedAccount principal, Set<SimpleGrantedAuthority> authorities, int tokenVersion, long expiresAt) {}
    /** Bộ nhớ đệm theo accountId hỗ trợ truy xuất an toàn đa luồng (ConcurrentHashMap). */
    private final Map<Long, CachedAuth> authCache = new ConcurrentHashMap<>();

    private final JwtService jwtService;
    private final AccountRepository accountRepository;
    private final EmployeeRepository employeeRepository;
    private final PermissionRepository permissionRepository;

    /**
     * Chức năng: Khởi tạo filter xác thực với các dependency xử lý JWT và truy vấn DB.
     * Đầu vào: jwtService, accountRepository, employeeRepository, permissionRepository.
     * Xử lý & Kết quả: Gán các bean được Spring tiêm vào các trường của lớp.
     */
    public JwtAuthenticationFilter(
            JwtService jwtService,
            AccountRepository accountRepository,
            EmployeeRepository employeeRepository,
            PermissionRepository permissionRepository) {

        this.jwtService = jwtService;
        this.accountRepository = accountRepository;
        this.employeeRepository = employeeRepository;
        this.permissionRepository = permissionRepository;
    }

    /**
     * Chức năng: Chặn và xử lý xác thực cho từng HTTP request đi qua chuỗi filter bảo mật.
     * Đầu vào / Annotation: @Override; request, response, filterChain.
     * Xử lý & Kết quả: Nếu có header "Authorization: Bearer ..." thì gọi authenticate(token), sau đó chuyển tiếp request qua filterChain.
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String header = request.getHeader("Authorization");

        // Chỉ tiến hành xác thực JWT khi request gửi kèm chuẩn Bearer token
        if (header != null && header.startsWith("Bearer ")) {
            authenticate(header.substring(7));
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Chức năng: Xác thực chuỗi JWT, đối chiếu trạng thái tài khoản/nhân sự và thiết lập SecurityContext.
     * Đầu vào: token (chuỗi JWT đã tách bỏ tiền tố "Bearer ").
     * Xử lý & Kết quả: Giải mã token qua JwtService, ưu tiên lấy từ authCache nếu còn hạn và khớp tokenVersion; ngược lại kiểm tra DB (tài khoản active, tokenVersion khớp, nhân viên đang làm việc), cập nhật cache và gán Authentication vào SecurityContextHolder.
     */
    private void authenticate(String token) {
        SecurityContextHolder.clearContext();

        try {
            Claims claims = jwtService.parse(token);

            Long accountId = claims.get("account_id", Long.class);
            Integer tokenVersion = claims.get("token_version", Integer.class);

            // Từ chối âm thầm nếu token thiếu claim định danh hoặc phiên bản token
            if (accountId == null || tokenVersion == null) {
                return;
            }

            long now = System.currentTimeMillis();
            CachedAuth cached = authCache.get(accountId);
            // Dùng lại thông tin xác thực trong cache nếu cùng tokenVersion và chưa quá TTL 60 giây
            if (cached != null && cached.tokenVersion() == tokenVersion && now < cached.expiresAt()) {
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(cached.principal(), null, cached.authorities()));
                return;
            }

            Account account = accountRepository.findById(accountId).orElse(null);

            // Kiểm tra tài khoản tồn tại, đang hoạt động, khớp tokenVersion (chống token cũ sau đổi mật khẩu/logout) và nhân viên còn trạng thái DANG_LAM
            if (account == null
                    || !account.isActive()
                    || account.getTokenVersion() != tokenVersion
                    || !employeeRepository.existsByEmployeeIdAndEmploymentStatus(
                            account.getEmployeeId(),
                            EmploymentStatus.DANG_LAM)) {
                authCache.remove(accountId);
                return;
            }

            AuthenticatedAccount principal = new AuthenticatedAccount(
                    account.getAccountId(),
                    account.getEmployeeId(),
                    account.getUsername(),
                    account.getRole().getRoleCode());

            Set<SimpleGrantedAuthority> authorities = buildAuthorities(account);
            authCache.put(accountId, new CachedAuth(principal, authorities, tokenVersion, now + AUTH_CACHE_TTL_MS));

            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    principal,
                    null,
                    authorities);

            SecurityContextHolder.getContext().setAuthentication(authentication);

        } catch (JwtException | IllegalArgumentException ignored) {
            // Token sai chữ ký, hết hạn hoặc sai định dạng -> xóa sạch SecurityContext để Security xử lý 401
            SecurityContextHolder.clearContext();
        }
    }

    /**
     * Chức năng: Tổng hợp tập quyền (Authorities) của tài khoản từ vai trò (Role) và bảng phân quyền (Permission).
     * Đầu vào: account (thực thể tài khoản đã xác thực).
     * Xử lý & Kết quả: Thêm quyền ROLE_<roleCode>, các mã permission từ PermissionRepository và trả về Set<SimpleGrantedAuthority>.
     */
    private Set<SimpleGrantedAuthority> buildAuthorities(Account account) {
        Set<SimpleGrantedAuthority> authorities = new HashSet<>();

        authorities.add(new SimpleGrantedAuthority(
                "ROLE_" + account.getRole().getRoleCode()));

        permissionRepository.findCodesByRoleId(
                account.getRole().getRoleId()).forEach(code -> {
            authorities.add(new SimpleGrantedAuthority(code));
            // Bổ sung các mã quyền tương thích cho tính năng tự xem phiếu lương của nhân viên
            if ("PAYSLIP_SELF_READ".equals(code)) {
                authorities.add(new SimpleGrantedAuthority("payslip.self.view"));
                authorities.add(new SimpleGrantedAuthority("payroll.self.view"));
            }
        });

        return authorities;
    }
}
