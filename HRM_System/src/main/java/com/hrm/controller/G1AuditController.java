package com.hrm.controller;

import java.security.Principal;
import java.time.*;
import java.util.Set;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.service.DepartmentHeadAccessService;
import com.hrm.util.PagingUtils;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Controller tra cứu lịch sử nhật ký kiểm toán (audit log) cho nhóm danh mục G1 (/g1/audit).
 * @RestController đánh dấu REST controller trả JSON; @RequestMapping("/g1/audit") khai báo đường dẫn gốc.
 */
@RestController
@RequestMapping("/g1/audit")
public class G1AuditController {
    private final JdbcTemplate jdbc;
    private final DepartmentHeadAccessService access;
    private final com.hrm.service.AuditReadPolicy policy;
    /**
     * Khởi tạo controller với JdbcTemplate truy vấn trực tiếp, service kiểm tra quyền đọc và chính sách lọc phạm vi audit.
     */
    public G1AuditController(JdbcTemplate jdbc, DepartmentHeadAccessService access, com.hrm.service.AuditReadPolicy policy) {
        this.jdbc=jdbc; this.access=access; this.policy=policy;
    }

    /**
     * Record đại diện một bản ghi lịch sử thay đổi (audit entry) trả về cho giao diện.
     */
    public record Entry(Long auditId, Long actorAccountId, String occurredAt, String action,
            String targetTable, String targetRecordKey, String reason, String beforeDataJson, String afterDataJson) {}

    /**
     * Chức năng: GET /g1/audit - Truy vấn phân trang lịch sử thay đổi của một bản ghi nhân viên, phòng ban hoặc chức vụ.
     * Đầu vào: @RequestParam targetTable, recordId, page, size và Principal (tài khoản đang đăng nhập).
     * Xử lý & Kết quả: Kiểm tra quyền đọc, lọc phạm vi dữ liệu theo AuditReadPolicy, truy vấn dbo.audit_logs và trả về Page<Entry>.
     */
    @GetMapping
    public Page<Entry> history(@RequestParam String targetTable, @RequestParam Long recordId,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="10") int size, Principal principal) {
        access.requireReader(principal);
        var actor=com.hrm.service.PersonnelScopeService.current();
        // Chỉ ADMIN hoặc HR mới được xem audit phòng ban/chức vụ; trưởng phòng chỉ xem được lịch sử nhân viên thuộc phòng mình
        if(actor!=null&&!Set.of("ADMIN","HR").contains(actor.roleCode())&&!"employees".equals(targetTable))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Trưởng phòng chỉ được xem lịch sử hồ sơ nhân viên trong phòng");
        // Chặn tên bảng ngoài danh sách cho phép hoặc recordId không dương
        if (!Set.of("employees","departments","positions").contains(targetTable) || recordId<=0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Đối tượng audit G1 không hợp lệ");
        boolean hr = com.hrm.service.PersonnelScopeService.isHr();
        // Áp dụng chính sách kiểm tra quyền truy cập bản ghi theo vai trò (HR theo phạm vi phòng ban, danh mục chung chỉ ADMIN)
        if (!hr || "positions".equals(targetTable)) policy.require(targetTable, recordId);
        String scopeFilter = hr ? " AND " + policy.hrFeedPredicate() + " " : "";
        Pageable paging=PagingUtils.create(page,size,Sort.by(Sort.Direction.DESC,"auditId"));
        String idColumn=switch(targetTable) { case "employees" -> "employee_id"; case "departments" -> "department_id"; default -> "position_id"; };
        // Both table and column are selected from a closed server-side whitelist.
        Integer exists=jdbc.queryForObject("SELECT COUNT(*) FROM dbo."+targetTable+" WHERE "+idColumn+"=?",Integer.class,recordId);
        // Báo lỗi 404 nếu đối tượng cần xem audit không tồn tại
        if(exists==null || exists==0) throw new ResourceNotFoundException("Không tìm thấy đối tượng audit: "+recordId);
        Long count=jdbc.queryForObject("SELECT COUNT_BIG(*) FROM dbo.audit_logs a WHERE target_table=? AND target_record_key=?"+scopeFilter,Long.class,targetTable,recordId.toString());
        // Với HR, nếu không có bản ghi audit nào thuộc phạm vi vẫn phải xác thực lại quyền trên đối tượng mục tiêu
        if(hr && (count==null || count==0)) policy.require(targetTable, recordId);
        var rows=jdbc.query("""
                SELECT audit_id,actor_account_id,occurred_at,action,target_table,target_record_key,
                    reason,before_data_json,after_data_json FROM dbo.audit_logs a
                WHERE target_table=? AND target_record_key=?
                """+scopeFilter+"""
                ORDER BY audit_id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
                """,(rs,n)->new Entry(rs.getLong("audit_id"),(Long)rs.getObject("actor_account_id"),
                        rs.getObject("occurred_at",LocalDateTime.class).atOffset(ZoneOffset.UTC).toString(),
                        rs.getString("action"),rs.getString("target_table"),rs.getString("target_record_key"),
                        rs.getString("reason"),policy.snapshot(targetTable, recordId.toString(), rs.getString("before_data_json")),
                        policy.snapshot(targetTable, recordId.toString(), rs.getString("after_data_json"))),
                targetTable,recordId.toString(),paging.getOffset(),paging.getPageSize());
        return new PageImpl<>(rows,paging,count==null?0:count);
    }
}
