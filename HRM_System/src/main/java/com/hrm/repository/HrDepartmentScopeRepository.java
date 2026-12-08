package com.hrm.repository;

import com.hrm.dto.HrScopeDTOs.ScopeView;
import com.hrm.dto.HrScopeDTOs.ActiveDepartment;
import com.hrm.dto.HrScopeDTOs.DepartmentOption;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Repository sử dụng {@link JdbcTemplate} để quản lý phạm vi phòng ban phụ trách của tài khoản HR ({@code hr_department_scopes}).
 * Hỗ trợ kiểm tra phân quyền dữ liệu theo phòng ban, xin khóa đồng thời ở mức SQL Server và ghi nhật ký kiểm toán ({@code audit_logs}).
 * {@code @Repository} đánh dấu bean tầng truy xuất dữ liệu (DAO) để Spring quản lý và chuyển đổi ngoại lệ SQL.
 */
@Repository
public class HrDepartmentScopeRepository {
    // Đối tượng JdbcTemplate dùng để thực thi các câu lệnh SQL thuần trên SQL Server
    private final JdbcTemplate jdbc;

    /**
     * Khởi tạo repository với {@link JdbcTemplate} do Spring tiêm phụ thuộc (Constructor Injection).
     *
     * @param jdbc đối tượng thực thi truy vấn JDBC
     */
    public HrDepartmentScopeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Ánh xạ mỗi dòng kết quả từ bảng hr_department_scopes sang record ScopeView
    private static final RowMapper<ScopeView> MAPPER = (r, i) -> new ScopeView(
            r.getLong("scope_id"), r.getLong("hr_account_id"), r.getLong("department_id"),
            r.getTimestamp("effective_from").toLocalDateTime(),
            nullableTime(r.getTimestamp("effective_to")), nullableTime(r.getTimestamp("revoked_at")),
            r.getObject("revoked_by", Long.class), r.getTimestamp("created_at").toLocalDateTime(),
            r.getLong("created_by"), nullableTime(r.getTimestamp("updated_at")),
            r.getObject("updated_by", Long.class));

    /**
     * Chức năng: Chuyển đổi giá trị {@link Timestamp} từ DB sang {@link LocalDateTime} an toàn với giá trị null.
     * Đầu vào: Đối tượng {@code Timestamp} có thể null.
     * Kết quả: {@code LocalDateTime} tương ứng hoặc {@code null}.
     */
    private static LocalDateTime nullableTime(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách phân công phạm vi phòng ban của HR trong hệ thống.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Truy vấn bảng {@code hr_department_scopes} sắp xếp theo {@code scope_id}, trả về {@code List<ScopeView>}.
     */
    public List<ScopeView> all() {
        return jdbc.query("SELECT * FROM dbo.hr_department_scopes ORDER BY scope_id", MAPPER);
    }

    /**
     * Chức năng: Lấy danh sách phòng ban đang còn hiệu lực phân công cho một tài khoản HR.
     * Đầu vào: {@code accountId} là ID tài khoản HR.
     * Xử lý & Kết quả: JOIN {@code hr_department_scopes} với {@code departments}, lọc bản ghi chưa thu hồi và còn hạn theo {@code SYSUTCDATETIME()}, trả về {@code List<ActiveDepartment>}.
     */
    public List<ActiveDepartment> activeDepartments(long accountId) {
        return jdbc.query("""
            SELECT DISTINCT d.department_id, d.department_name
            FROM dbo.hr_department_scopes hs
            JOIN dbo.departments d ON d.department_id=hs.department_id
            WHERE hs.hr_account_id=? AND hs.revoked_at IS NULL
              AND hs.effective_from<=SYSUTCDATETIME()
              AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME())
            ORDER BY d.department_name, d.department_id
            """, (r, i) -> new ActiveDepartment(r.getLong("department_id"), r.getString("department_name")), accountId);
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách phòng ban kèm cờ đánh dấu ({@code assigned}) xem tài khoản HR hiện có được gán hay không.
     * Đầu vào: {@code accountId} là ID tài khoản HR cần kiểm tra.
     * Xử lý & Kết quả: Dùng {@code CASE WHEN EXISTS} kiểm tra phạm vi đang hiệu lực trên từng phòng ban, trả về {@code List<DepartmentOption>}.
     */
    public List<DepartmentOption> departmentOptions(long accountId) {
        return jdbc.query("""
            SELECT d.department_id, d.department_name, d.is_active,
              CASE WHEN EXISTS (SELECT 1 FROM dbo.hr_department_scopes hs
                WHERE hs.hr_account_id=? AND hs.department_id=d.department_id AND hs.revoked_at IS NULL
                  AND hs.effective_from<=SYSUTCDATETIME()
                  AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME()))
              THEN 1 ELSE 0 END AS assigned
            FROM dbo.departments d ORDER BY d.department_name, d.department_id
            """, (r, i) -> new DepartmentOption(r.getLong("department_id"), r.getString("department_name"),
                r.getBoolean("is_active"), r.getBoolean("assigned")), accountId);
    }

    /**
     * Chức năng: Lấy các phạm vi đang có hiệu lực tại thời điểm {@code now} kèm khóa cập nhật để xử lý thay đổi đồng bộ.
     * Đầu vào: {@code accountId} là ID tài khoản HR, {@code now} là mốc thời gian kiểm tra hiệu lực.
     * Xử lý & Kết quả: Truy vấn dùng gợi ý khóa {@code WITH (UPDLOCK, HOLDLOCK)}, trả về {@code List<ScopeView>}.
     */
    public List<ScopeView> currentScopesForUpdate(long accountId, LocalDateTime now) {
        return jdbc.query("""
            SELECT * FROM dbo.hr_department_scopes WITH (UPDLOCK, HOLDLOCK)
            WHERE hr_account_id=? AND revoked_at IS NULL AND effective_from<=?
              AND (effective_to IS NULL OR effective_to>?) ORDER BY department_id, scope_id
            """, MAPPER, accountId, now, now);
    }

    /**
     * Chức năng: Lấy danh sách ID các phòng ban đã được lên lịch phân công trong tương lai của tài khoản HR.
     * Đầu vào: {@code accountId} là ID tài khoản HR, {@code now} là mốc thời gian hiện tại.
     * Xử lý & Kết quả: Truy vấn các bản ghi chưa thu hồi có {@code effective_from > now} kèm khóa dòng, trả về {@code List<Long>}.
     */
    public List<Long> futureDepartmentIds(long accountId, LocalDateTime now) {
        return jdbc.queryForList("""
            SELECT DISTINCT department_id FROM dbo.hr_department_scopes WITH (UPDLOCK, HOLDLOCK)
            WHERE hr_account_id=? AND revoked_at IS NULL AND effective_from>?
            """, Long.class, accountId, now);
    }

    /**
     * Chức năng: Khóa độc quyền trên toàn tài khoản HR trong phạm vi transaction để tuần tự hóa các thao tác gán/thu hồi phạm vi.
     * Đầu vào: {@code accountId} là ID tài khoản HR cần khóa.
     * Xử lý & Kết quả: Gọi {@code sys.sp_getapplock} (timeout 10 giây) và khóa dòng trong bảng {@code accounts}; ném {@code IllegalStateException} nếu không xin được khóa.
     */
    public void lockAccount(long accountId) {
        Integer result = jdbc.queryForObject("""
            SET NOCOUNT ON;
            DECLARE @result int;
            EXEC @result = sys.sp_getapplock
              @Resource=?, @LockMode='Exclusive', @LockOwner='Transaction', @LockTimeout=10000;
            SELECT @result;
            """, Integer.class, "hrscope-account:" + accountId);
        // Chặn xử lý nếu không xin được khóa ứng dụng trong thời gian chờ để tránh xung đột ghi
        if (result == null || result < 0) throw new IllegalStateException("Không thể khóa phạm vi HR");
        // Serialize scope writes with account status and role changes as well.
        jdbc.query("SELECT account_id FROM dbo.accounts WITH (UPDLOCK, HOLDLOCK) WHERE account_id=?",
                rs -> { }, accountId);
    }

    /**
     * Chức năng: Tìm thông tin một bản ghi phạm vi phòng ban HR theo khóa chính.
     * Đầu vào: {@code id} là {@code scope_id}.
     * Xử lý & Kết quả: Truy vấn bảng {@code hr_department_scopes}, trả về {@code ScopeView} hoặc {@code null} nếu không tồn tại.
     */
    public ScopeView byId(long id) {
        return jdbc.query("SELECT * FROM dbo.hr_department_scopes WHERE scope_id=?", MAPPER, id)
                .stream().findFirst().orElse(null);
    }

    /**
     * Chức năng: Tìm bản ghi phạm vi phòng ban HR theo khóa chính kèm khóa dòng để cập nhật hoặc thu hồi an toàn.
     * Đầu vào: {@code id} là {@code scope_id}.
     * Xử lý & Kết quả: Truy vấn với {@code WITH (UPDLOCK, HOLDLOCK)}, trả về {@code ScopeView} hoặc {@code null}.
     */
    public ScopeView byIdForUpdate(long id) {
        return jdbc
                .query("SELECT * FROM dbo.hr_department_scopes WITH (UPDLOCK, HOLDLOCK) WHERE scope_id=?", MAPPER, id)
                .stream().findFirst().orElse(null);
    }

    /**
     * Chức năng: Lấy mốc thời gian UTC hiện tại đồng bộ trực tiếp từ SQL Server.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Thực thi {@code SYSUTCDATETIME()} ép kiểu {@code datetime2(3)}, trả về {@code LocalDateTime}.
     */
    public LocalDateTime utcNow() {
        return jdbc.queryForObject("SELECT CAST(SYSUTCDATETIME() AS datetime2(3))", LocalDateTime.class);
    }

    /**
     * Chức năng: Kiểm tra tài khoản HR có đang được phân công phụ trách phòng ban chỉ định tại thời điểm hiện tại hay không.
     * Đầu vào: {@code hrAccountId} là ID tài khoản HR, {@code departmentId} là ID phòng ban.
     * Xử lý & Kết quả: Đếm bản ghi chưa thu hồi và còn hiệu lực trong {@code hr_department_scopes}, trả về {@code boolean}.
     */
    public boolean activeScope(long hrAccountId, long departmentId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*) FROM dbo.hr_department_scopes
                WHERE hr_account_id=? AND department_id=? AND revoked_at IS NULL
                  AND effective_from <= SYSUTCDATETIME()
                  AND (effective_to IS NULL OR effective_to > SYSUTCDATETIME())
                """, Integer.class, hrAccountId, departmentId);
        return n != null && n > 0;
    }

    /**
     * Chức năng: Kiểm tra tài khoản có phải là Quản trị viên ({@code ADMIN}) đang hoạt động hay không.
     * Đầu vào: {@code accountId} là ID tài khoản cần kiểm tra.
     * Xử lý & Kết quả: JOIN {@code accounts} với {@code roles} kiểm tra {@code is_active=1} và {@code role_code='ADMIN'}, trả về {@code boolean}.
     */
    public boolean isActiveAdmin(long accountId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*) FROM dbo.accounts a JOIN dbo.roles r ON r.role_id=a.role_id
                WHERE a.account_id=? AND a.is_active=1 AND r.role_code='ADMIN'
                """, Integer.class, accountId);
        return n != null && n == 1;
    }

    /**
     * Chức năng: Kiểm tra tài khoản có mang vai trò {@code HR} hay không.
     * Đầu vào: {@code accountId} là ID tài khoản.
     * Xử lý & Kết quả: JOIN {@code accounts} với {@code roles} kiểm tra {@code role_code='HR'}, trả về {@code boolean}.
     */
    public boolean isHrAccount(long accountId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*) FROM dbo.accounts a JOIN dbo.roles r ON r.role_id=a.role_id
                WHERE a.account_id=? AND r.role_code='HR'
                """, Integer.class, accountId);
        return n != null && n == 1;
    }

    /**
     * Chức năng: Kiểm tra tài khoản có tồn tại trong bảng {@code accounts} hay không.
     * Đầu vào: {@code accountId} là ID tài khoản.
     * Xử lý & Kết quả: Đếm số bản ghi khớp {@code account_id}, trả về {@code boolean}.
     */
    public boolean accountExists(long accountId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM dbo.accounts WHERE account_id=?", Integer.class, accountId);
        return count != null && count == 1;
    }

    /**
     * Chức năng: Kiểm tra tài khoản có phải là {@code HR} đang hoạt động ({@code is_active=1}) hay không.
     * Đầu vào: {@code accountId} là ID tài khoản HR.
     * Xử lý & Kết quả: JOIN {@code accounts} với {@code roles} kiểm tra trạng thái kích hoạt và vai trò HR, trả về {@code boolean}.
     */
    public boolean isActiveHrAccount(long accountId) {
        Integer n = jdbc.queryForObject("""
                SELECT COUNT(*) FROM dbo.accounts a JOIN dbo.roles r ON a.role_id=r.role_id
                WHERE a.account_id=? AND a.is_active=1 AND r.role_code='HR'
                """, Integer.class, accountId);
        return n != null && n == 1;
    }

    /**
     * Chức năng: Kiểm tra phòng ban có tồn tại trong bảng {@code departments} hay không.
     * Đầu vào: {@code departmentId} là ID phòng ban.
     * Xử lý & Kết quả: Đếm số bản ghi khớp {@code department_id}, trả về {@code boolean}.
     */
    public boolean departmentExists(long departmentId) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM dbo.departments WHERE department_id=?",
                Integer.class, departmentId);
        return n != null && n == 1;
    }

    /**
     * Chức năng: Xin khóa ứng dụng ở mức transaction cho cặp {@code (hrAccountId, departmentId)} nhằm tránh trùng lặp khoảng hiệu lực khi thao tác song song.
     * Đầu vào: {@code hrAccountId} là ID tài khoản HR, {@code departmentId} là ID phòng ban.
     * Xử lý & Kết quả: Gọi {@code sys.sp_getapplock} (bắt buộc chạy trong {@code @Transactional}); ném {@code IllegalStateException} nếu không khóa được.
     *
     * Transaction-owned application lock. The owning service must
     * be @Transactional.
     */
    public void lockPair(long hrAccountId, long departmentId) {
        Integer result = jdbc.queryForObject("""
                SET NOCOUNT ON;
                DECLARE @result int;
                EXEC @result = sys.sp_getapplock
                  @Resource=?, @LockMode='Exclusive', @LockOwner='Transaction', @LockTimeout=10000;
                SELECT @result;
                """, Integer.class, "hrscope:" + hrAccountId + ":" + departmentId);
        // Ném ngoại lệ nếu không xin được khóa trên cặp HR - phòng ban để đảm bảo tính toàn vẹn dữ liệu
        if (result == null || result < 0)
            throw new IllegalStateException("Không thể khóa phân công HR");
    }

    /**
     * Chức năng: Kiểm tra khoảng thời gian hiệu lực mới {@code [from, to)} có bị chồng lấn với các phạm vi đang tồn tại hay không.
     * Đầu vào: {@code hrAccountId}, {@code departmentId}, mốc {@code from}, {@code to}, và {@code exceptId} (ID bản ghi bỏ qua khi chỉnh sửa).
     * Xử lý & Kết quả: Đếm bản ghi chưa thu hồi giao nhau về thời gian trong {@code hr_department_scopes}, trả về {@code boolean}.
     */
    public boolean overlaps(long hrAccountId, long departmentId, LocalDateTime from,
            LocalDateTime to, long exceptId) {
        Long n = jdbc.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.hr_department_scopes
                WHERE hr_account_id=? AND department_id=? AND scope_id<>? AND revoked_at IS NULL
                  AND (effective_to IS NULL OR effective_to > ?)
                  AND (? IS NULL OR effective_from < ?)
                """, Long.class, hrAccountId, departmentId, exceptId, from, to, to);
        return n != null && n > 0;
    }

    /**
     * Chức năng: Cấp mới quyền phụ trách một phòng ban cho tài khoản HR.
     * Đầu vào: {@code hr} (ID HR), {@code dept} (ID phòng ban), {@code from}/{@code to} (thời gian hiệu lực), {@code admin} (ID người thực hiện).
     * Xử lý & Kết quả: {@code INSERT} vào {@code hr_department_scopes} kèm {@code OUTPUT INSERTED.scope_id}, trả về ID bản ghi vừa tạo.
     */
    public long grant(long hr, long dept, LocalDateTime from, LocalDateTime to, long admin) {
        return jdbc.queryForObject("""
                INSERT INTO dbo.hr_department_scopes
                    (hr_account_id,department_id,effective_from,effective_to,created_by)
                OUTPUT INSERTED.scope_id VALUES (?,?,?,?,?)
                """, Long.class, hr, dept, from, to, admin);
    }

    /**
     * Chức năng: Cập nhật khoảng thời gian hiệu lực của một phân công phạm vi HR chưa bị thu hồi.
     * Đầu vào: {@code id} ({@code scope_id}), {@code from}/{@code to} mới, và {@code admin} (ID người cập nhật).
     * Xử lý & Kết quả: {@code UPDATE} bảng {@code hr_department_scopes} với điều kiện {@code revoked_at IS NULL}, trả về số dòng được cập nhật.
     */
    public int change(long id, LocalDateTime from, LocalDateTime to, long admin) {
        return jdbc.update("""
                UPDATE dbo.hr_department_scopes SET effective_from=?, effective_to=?,
                    updated_at=SYSUTCDATETIME(), updated_by=?
                WHERE scope_id=? AND revoked_at IS NULL
                """, from, to, admin, id);
    }

    /**
     * Chức năng: Thu hồi quyền phụ trách phòng ban của HR (đánh dấu thời điểm và người thu hồi).
     * Đầu vào: {@code id} ({@code scope_id}) cần thu hồi và {@code admin} (ID người thu hồi).
     * Xử lý & Kết quả: {@code UPDATE} gán {@code revoked_at}, {@code revoked_by} nếu bản ghi chưa bị thu hồi trước đó, trả về số dòng bị ảnh hưởng.
     */
    public int revoke(long id, long admin) {
        return jdbc.update("""
                UPDATE dbo.hr_department_scopes SET revoked_at=SYSUTCDATETIME(), revoked_by=?,
                    updated_at=SYSUTCDATETIME(), updated_by=?
                WHERE scope_id=? AND revoked_at IS NULL
                """, admin, admin, id);
    }

    /**
     * Chức năng: Chuyển dữ liệu hiện tại của bản ghi phạm vi sang chuỗi JSON chuẩn SQL Server để phục vụ lưu vết kiểm toán.
     * Đầu vào: {@code id} là {@code scope_id}.
     * Xử lý & Kết quả: Dùng {@code FOR JSON PATH, WITHOUT_ARRAY_WRAPPER} truy vấn bản ghi, trả về chuỗi JSON hoặc {@code null}.
     *
     * JSON is generated by SQL Server; the existing audit CHECK requires valid
     * JSON.
     */
    public String asJson(long id) {
        return jdbc.query("""
                SELECT (SELECT scope_id,hr_account_id,department_id,effective_from,effective_to,
                        revoked_at,revoked_by,created_at,created_by,updated_at,updated_by
                        FROM dbo.hr_department_scopes WHERE scope_id=?
                        FOR JSON PATH, WITHOUT_ARRAY_WRAPPER) AS json_value
                """, r -> r.next() ? r.getString(1) : null, id);
    }

    /**
     * Chức năng: Ghi nhật ký kiểm toán ({@code audit_logs}) cho các thao tác cấp, sửa hoặc thu hồi phạm vi phòng ban HR.
     * Đầu vào: {@code admin} (người thao tác), {@code action} (hành động), {@code scopeId}, {@code reason} (lý do), {@code before}/{@code after} (JSON trước và sau).
     * Xử lý & Kết quả: {@code INSERT} bản ghi vào {@code dbo.audit_logs}, không trả về giá trị.
     */
    public void audit(long admin, String action, long scopeId, String reason, String before, String after) {
        jdbc.update("""
                INSERT INTO dbo.audit_logs
                    (actor_account_id,action,target_table,target_record_key,reason,
                     before_data_json,after_data_json)
                VALUES (?,?,'hr_department_scopes',?,?,?,?)
                """, admin, action, Long.toString(scopeId), reason, before, after);
    }
}
