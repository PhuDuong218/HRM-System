package com.hrm.service;

import com.hrm.dto.HrScopeDTOs.*;
import com.hrm.repository.HrDepartmentScopeRepository;
import com.hrm.security.AuthenticatedAccount;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service quản lý phạm vi phòng ban (department scope) được phân công cho tài khoản HR.
 * Annotation @Service đánh dấu bean xử lý nghiệp vụ trong Spring; chỉ ADMIN đang hoạt động mới có quyền thao tác,
 * đồng thời áp dụng khóa bi quan theo thứ tự (tài khoản -> cặp HR-phòng ban) để tránh xung đột và ghi audit log.
 */
@Service
public class HrDepartmentScopeService {
    private final HrDepartmentScopeRepository repository;

    /**
     * Khởi tạo service với repository quản lý phạm vi phòng ban HR.
     *
     * @param repository repository truy vấn và cập nhật bảng phân công phạm vi HR
     */
    public HrDepartmentScopeService(HrDepartmentScopeRepository repository) {
        this.repository = repository;
    }

    /**
     * Chức năng: Xác thực người thực hiện là ADMIN đang hoạt động.
     * Đầu vào: Thông tin tài khoản đang đăng nhập {@code actor}.
     * Xử lý & Kết quả: Kiểm tra vai trò ADMIN và truy vấn {@code repository.isActiveAdmin}; ném FORBIDDEN nếu không hợp lệ, trả về {@code accountId}.
     */
    private long admin(AuthenticatedAccount actor) {
        // Chặn mọi tài khoản không phải ADMIN đang hoạt động quản lý phạm vi HR
        if (actor == null || actor.accountId() == null || !"ADMIN".equals(actor.roleCode())
                || !repository.isActiveAdmin(actor.accountId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ ADMIN đang hoạt động được quản lý phạm vi HR");
        return actor.accountId();
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ của khoảng thời gian hiệu lực phân công (theo giờ UTC).
     * Đầu vào: Thời điểm bắt đầu {@code from} và kết thúc {@code to} (có thể null nếu vô thời hạn).
     * Xử lý & Kết quả: Ném BAD_REQUEST nếu thiếu {@code from} hoặc {@code to} không nằm sau {@code from}.
     */
    private void dates(LocalDateTime from, LocalDateTime to) {
        if (from == null || (to != null && !to.isAfter(from)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng hiệu lực UTC không hợp lệ");
    }

    /**
     * Chức năng: Đảm bảo khoảng hiệu lực mới không chồng lấn với các phân công khác của cùng cặp HR - phòng ban.
     * Đầu vào: Mã tài khoản HR, mã phòng ban, khoảng thời gian {@code from}-{@code to} và {@code id} bản ghi cần bỏ qua.
     * Xử lý & Kết quả: Gọi {@code repository.overlaps}; nếu bị trùng sẽ ném lỗi CONFLICT (409).
     */
    private void noOverlap(long hr, long department, LocalDateTime from, LocalDateTime to, long id) {
        if (repository.overlaps(hr, department, from, to, id))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Phân công HR chồng lấn");
    }

    /**
     * Chức năng: Lấy và khóa bản ghi phân công hiện có để chuẩn bị cập nhật hoặc thu hồi.
     * Đầu vào: Mã phân công {@code id}.
     * Xử lý & Kết quả: Gọi {@code repository.byIdForUpdate}; ném NOT_FOUND nếu không tồn tại hoặc CONFLICT nếu đã bị thu hồi trước đó.
     */
    private ScopeView existing(long id) {
        ScopeView current = repository.byIdForUpdate(id);
        if (current == null)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phân công");
        // Không cho phép thao tác lại trên bản ghi phân công đã thu hồi
        if (current.revokedAt() != null)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Phân công đã thu hồi không được kích hoạt lại");
        return current;
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách phân công phạm vi phòng ban của tất cả tài khoản HR.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)} tối ưu giao dịch chỉ đọc; yêu cầu tài khoản ADMIN.
     * Xử lý & Kết quả: Gọi {@code admin(actor)} và trả về danh sách {@code ScopeView} từ {@code repository.all()}.
     */
    @Transactional(readOnly = true)
    public List<ScopeView> all(AuthenticatedAccount actor) {
        admin(actor);
        return repository.all();
    }

    /**
     * Chức năng: Lấy danh sách phòng ban đang có hiệu lực quản lý của một tài khoản HR.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)}; nhận {@code actor} (ADMIN) và {@code accountId} của HR.
     * Xử lý & Kết quả: Kiểm tra {@code accountId > 0} và trả về danh sách {@code ActiveDepartment} từ {@code repository.activeDepartments}.
     */
    @Transactional(readOnly = true)
    public List<ActiveDepartment> activeDepartments(AuthenticatedAccount actor, long accountId) {
        admin(actor);
        if (accountId <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tài khoản không hợp lệ");
        return repository.activeDepartments(accountId);
    }

    /**
     * Chức năng: Cấp mới quyền quản lý một phòng ban cho tài khoản HR theo khoảng thời gian hiệu lực.
     * Đầu vào / Annotation: {@code @Transactional} đảm bảo tính nguyên tử khi khóa, ghi phân công và lưu audit log.
     * Xử lý & Kết quả: Kiểm tra quyền ADMIN, ngày hiệu lực, tài khoản HR và phòng ban tồn tại; khóa theo thứ tự tài khoản -> cặp HR-phòng ban,
     * kiểm tra không chồng lấn, gọi {@code repository.grant}, ghi audit {@code HR_SCOPE_GRANTED} và trả về {@code ScopeView}.
     */
    @Transactional
    public ScopeView grant(AuthenticatedAccount actor, GrantRequest request) {
        long by = admin(actor);
        dates(request.effectiveFrom(), request.effectiveTo());
        if (!repository.isHrAccount(request.hrAccountId()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tài khoản được cấp phải là HR");
        if (!repository.departmentExists(request.departmentId()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Phòng ban không tồn tại");
        // Khóa cố định theo thứ tự tài khoản trước, cặp (HR, phòng ban) sau để tránh deadlock
        repository.lockAccount(request.hrAccountId());
        repository.lockPair(request.hrAccountId(), request.departmentId());
        noOverlap(request.hrAccountId(), request.departmentId(), request.effectiveFrom(), request.effectiveTo(), -1);
        long id = repository.grant(request.hrAccountId(), request.departmentId(),
                request.effectiveFrom(), request.effectiveTo(), by);
        repository.audit(by, "HR_SCOPE_GRANTED", id, request.reason(), null, repository.asJson(id));
        return repository.byId(id);
    }

    /**
     * Chức năng: Lấy danh sách các phòng ban lựa chọn để gán phạm vi cho một tài khoản HR.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)}; nhận {@code actor} (ADMIN) và {@code accountId}.
     * Xử lý & Kết quả: Kiểm tra tài khoản tồn tại qua {@code repository.accountExists}, trả về danh sách {@code DepartmentOption}.
     */
    @Transactional(readOnly = true)
    public List<DepartmentOption> departmentOptions(AuthenticatedAccount actor, long accountId) {
        admin(actor);
        if (accountId <= 0 || !repository.accountExists(accountId))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không tìm thấy tài khoản");
        return repository.departmentOptions(accountId);
    }

    /**
     * Chức năng: Khóa dòng tài khoản theo đúng thứ tự khóa của nghiệp vụ phạm vi trước khi bên gọi cập nhật tài khoản.
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code actor} (ADMIN) và {@code accountId}.
     * Xử lý & Kết quả: Kiểm tra quyền ADMIN, kiểm tra {@code accountId > 0} và gọi {@code repository.lockAccount}.
     */
    /** Lock in the same order as a scope change before the caller updates the account row. */
    @Transactional
    public void lockAccountForUpdate(AuthenticatedAccount actor, long accountId) {
        admin(actor);
        if (accountId <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tài khoản không hợp lệ");
        repository.lockAccount(accountId);
    }

    /**
     * Chức năng: Thay thế đồng bộ danh sách phòng ban đang quản lý của một tài khoản HR (cấp thêm phòng mới, thu hồi phòng bỏ chọn).
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code actor}, {@code accountId} và {@code request} chứa danh sách cũ kỳ vọng cùng danh sách mới.
     * Xử lý & Kết quả: Kiểm tra đầu vào, khóa tài khoản, đối chiếu lạc quan ({@code expectedDepartmentIds}), chặn bỏ sót phân công tương lai,
     * đảm bảo có ít nhất 1 phòng đang hoạt động, sau đó cấp mới/thu hồi từng cặp (sắp xếp ID để tránh deadlock), ghi audit và trả về danh sách mới.
     */
    @Transactional
    public List<ActiveDepartment> replaceDepartments(AuthenticatedAccount actor, long accountId, ReplaceDepartmentsRequest request) {
        long by = admin(actor);
        if (accountId <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tài khoản không hợp lệ");
        if (request == null || request.expectedDepartmentIds() == null || request.departmentIds() == null
                || request.departmentIds().isEmpty() || request.reason() == null || request.reason().isBlank()
                || request.reason().length() > 1000 || request.departmentIds().stream().anyMatch(id -> id == null || id <= 0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chọn ít nhất một phòng ban hợp lệ");
        repository.lockAccount(accountId);
        if (!repository.isHrAccount(accountId))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tài khoản phải có vai trò HR");
        LocalDateTime now = repository.utcNow();
        var current = repository.currentScopesForUpdate(accountId, now);
        Set<Long> currentIds = current.stream().map(ScopeView::departmentId).collect(Collectors.toSet());
        // Kiểm tra tranh chấp đồng thời (optimistic concurrency): nếu dữ liệu đã đổi thì yêu cầu tải lại
        if (!currentIds.equals(request.expectedDepartmentIds()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Phạm vi đã thay đổi. Vui lòng tải lại.");
        // Ngăn việc thay thế làm sót các phân công đã lên lịch cho tương lai
        if (repository.futureDepartmentIds(accountId, now).stream().anyMatch(id -> !request.departmentIds().contains(id)))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Có phân công phòng ban trong tương lai chưa được chọn. Vui lòng xử lý phân công đó trước.");
        var activeIds = repository.departmentOptions(accountId).stream().filter(DepartmentOption::active)
                .map(DepartmentOption::departmentId).collect(Collectors.toSet());
        // Phải giữ ít nhất một phòng ban đang hoạt động và không được gán mới phòng ban đã ngừng hoạt động
        if (request.departmentIds().stream().noneMatch(activeIds::contains)
                || request.departmentIds().stream().anyMatch(id -> !activeIds.contains(id) && !currentIds.contains(id)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Chọn ít nhất một phòng ban đang hoạt động; không thể thêm phòng ban đã ngừng sử dụng");
        // Duyệt theo thứ tự ID tăng dần để khóa cặp đồng bộ, tránh deadlock khi nhiều ADMIN cùng sửa
        for (long id : request.departmentIds().stream().sorted().toList()) {
            repository.lockPair(accountId, id);
            if (currentIds.contains(id)) continue;
            if (repository.overlaps(accountId, id, now, null, -1L))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Có phân công tương lai bị chồng lấn. Vui lòng kiểm tra lại.");
            long scopeId = repository.grant(accountId, id, now, null, by);
            repository.audit(by, "HR_SCOPE_GRANTED", scopeId, request.reason().trim(), null, repository.asJson(scopeId));
        }
        for (var scope : current) {
            if (request.departmentIds().contains(scope.departmentId())) continue;
            repository.lockPair(accountId, scope.departmentId());
            String before = repository.asJson(scope.scopeId());
            if (repository.revoke(scope.scopeId(), by) != 1)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Không thể cập nhật phạm vi. Vui lòng tải lại.");
            repository.audit(by, "HR_SCOPE_REVOKED", scope.scopeId(), request.reason().trim(), before, repository.asJson(scope.scopeId()));
        }
        return repository.activeDepartments(accountId);
    }

    /**
     * Chức năng: Cập nhật khoảng thời gian hiệu lực của một bản ghi phân công phạm vi HR.
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code actor} (ADMIN), mã phân công {@code id} và {@code request}.
     * Xử lý & Kết quả: Khóa tài khoản và phân công, kiểm tra không sửa ngày bắt đầu đã hiệu lực hoặc phân công đã hết hạn,
     * đảm bảo HR đang hoạt động không bị mất phòng ban quản lý cuối cùng, cập nhật DB, ghi audit {@code HR_SCOPE_UPDATED} và trả về {@code ScopeView}.
     */
    @Transactional
    public ScopeView update(AuthenticatedAccount actor, long id, UpdateRequest request) {
        long by = admin(actor);
        dates(request.effectiveFrom(), request.effectiveTo());
        ScopeView snapshot = repository.byId(id);
        if (snapshot == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phân công");
        repository.lockAccount(snapshot.hrAccountId());
        ScopeView current = existing(id);
        repository.lockPair(current.hrAccountId(), current.departmentId());
        // So sánh với giờ UTC của cơ sở dữ liệu, tuyệt đối không dùng giờ máy client
        // Compare with database UTC, never with client clock.
        LocalDateTime nowUtc = repository.utcNow();
        if (!current.effectiveFrom().isAfter(nowUtc)
                && !current.effectiveFrom().equals(request.effectiveFrom()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Không được đổi ngày bắt đầu khi phân công đã hiệu lực");
        // Nếu đã hết hạn thì không cho sửa ngày kết thúc vì sẽ vô tình kích hoạt lại phân công cũ
        // If already expired, changing the end would implicitly reinstate a past grant.
        if (current.effectiveTo() != null && !current.effectiveTo().isAfter(nowUtc))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Phân công đã hết hạn; hãy cấp phân công mới");
        // Tài khoản HR đang hoạt động phải luôn còn ít nhất 1 phòng ban quản lý hiệu lực
        if (repository.isActiveHrAccount(current.hrAccountId()) && !current.effectiveFrom().isAfter(nowUtc)
                && request.effectiveTo() != null && !request.effectiveTo().isAfter(nowUtc)
                && repository.activeDepartments(current.hrAccountId()).size() <= 1)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "HR phải có ít nhất một phòng ban quản lý");
        noOverlap(current.hrAccountId(), current.departmentId(), request.effectiveFrom(), request.effectiveTo(), id);
        String before = repository.asJson(id);
        if (repository.change(id, request.effectiveFrom(), request.effectiveTo(), by) != 1)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không thể cập nhật phân công");
        repository.audit(by, "HR_SCOPE_UPDATED", id, request.reason(), before, repository.asJson(id));
        return repository.byId(id);
    }

    /**
     * Chức năng: Thu hồi một phân công phạm vi phòng ban của HR.
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code actor} (ADMIN), mã phân công {@code id} và lý do thu hồi {@code request}.
     * Xử lý & Kết quả: Khóa tài khoản và cặp HR-phòng ban, kiểm tra HR đang hoạt động không bị mất phòng ban cuối cùng,
     * gọi {@code repository.revoke}, ghi audit {@code HR_SCOPE_REVOKED} và trả về {@code ScopeView}.
     */
    @Transactional
    public ScopeView revoke(AuthenticatedAccount actor, long id, RevokeRequest request) {
        long by = admin(actor);
        ScopeView snapshot = repository.byId(id);
        if (snapshot == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phân công");
        repository.lockAccount(snapshot.hrAccountId());
        ScopeView current = existing(id);
        repository.lockPair(current.hrAccountId(), current.departmentId());
        LocalDateTime now = repository.utcNow();
        // Ngăn thu hồi phòng ban hiệu lực cuối cùng nếu tài khoản HR vẫn đang hoạt động
        if (repository.isActiveHrAccount(current.hrAccountId()) && !current.effectiveFrom().isAfter(now)
                && (current.effectiveTo() == null || current.effectiveTo().isAfter(now))
                && repository.activeDepartments(current.hrAccountId()).size() <= 1)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "HR phải có ít nhất một phòng ban quản lý");
        String before = repository.asJson(id);
        if (repository.revoke(id, by) != 1)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không thể thu hồi phân công");
        repository.audit(by, "HR_SCOPE_REVOKED", id, request.reason(), before, repository.asJson(id));
        return repository.byId(id);
    }
}
