package com.hrm.controller;

import java.security.Principal;
import java.util.Map;
import com.hrm.service.PersonnelAccessService;
import com.hrm.service.PersonnelWorkflowSupport;
import com.hrm.util.PagingUtils;
import org.springframework.data.domain.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

/**
 * Controller REST tra cứu nhật ký kiểm toán (audit log) cho các nghiệp vụ nhân sự nhóm G2.
 * Ánh xạ đường dẫn gốc {@code /personnel/audit} và {@code /g2/audit}; {@code @RestController} trả về dữ liệu JSON trực tiếp.
 */
@RestController
@RequestMapping({"/personnel/audit","/g2/audit"})
public class PersonnelAuditController {
    private final JdbcTemplate jdbc;
    private final PersonnelAccessService access;
    private final com.hrm.service.AuditReadPolicy policy;
    /**
     * Khởi tạo controller tra cứu audit với {@code JdbcTemplate}, {@code PersonnelAccessService} và chính sách kiểm soát đọc {@code AuditReadPolicy}.
     */
    public PersonnelAuditController(JdbcTemplate jdbc,PersonnelAccessService access,com.hrm.service.AuditReadPolicy policy){this.jdbc=jdbc;this.access=access;this.policy=policy;}
    /**
     * Chức năng: Lấy lịch sử thay đổi (audit log) có phân trang của một bản ghi nhân sự ({@code GET /personnel/audit} hoặc {@code /g2/audit}).
     * Đầu vào: {@code @RequestParam targetTable} (tên bảng G2), {@code recordId} (khóa bản ghi), {@code page}/{@code size} (phân trang) và {@code Principal} người dùng.
     * Xử lý & Kết quả: Kiểm tra quyền quản lý qua {@code access.manager(p)}, xác thực bảng hợp lệ, áp dụng bộ lọc phạm vi HR qua {@code AuditReadPolicy}, truy vấn {@code dbo.audit_logs} bằng {@code jdbc} và trả về {@code Page<Map<String,Object>>}.
     */
    @GetMapping
    public Page<Map<String,Object>> history(@RequestParam String targetTable,@RequestParam long recordId,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size,Principal p) {
        access.manager(p);
        // Chỉ cho phép tra cứu audit trên danh sách bảng nghiệp vụ G2 được hỗ trợ và ID dương
        if(!java.util.Set.of("qualification_levels","employee_qualifications","leave_types","leave_entitlements","employee_requests").contains(targetTable)||recordId<=0)
            throw PersonnelWorkflowSupport.bad("Đối tượng audit G2 không hợp lệ");
        boolean hr = com.hrm.service.PersonnelScopeService.isHr();
        // Bắt buộc kiểm tra quyền đọc bản ghi gốc đối với vai trò ngoài HR hoặc bảng danh mục dùng chung
        if (!hr || java.util.Set.of("qualification_levels","leave_types").contains(targetTable))
            policy.require(targetTable, recordId);
        String scopeFilter = hr ? " AND " + policy.hrFeedPredicate() + " " : "";
        var paging=PagingUtils.create(page,size,Sort.unsorted());
        long count=jdbc.queryForObject("SELECT COUNT_BIG(*) FROM dbo.audit_logs a WHERE target_table=? AND target_record_key=?"+scopeFilter,Long.class,targetTable,Long.toString(recordId));
        // Nếu HR không thấy bản ghi log nào trong phạm vi feed thì kiểm tra lại quyền truy cập trực tiếp lên bản ghi
        if(hr && count==0) policy.require(targetTable,recordId);
        // Truy vấn danh sách audit log theo thứ tự mới nhất với phân trang OFFSET/FETCH của SQL Server
        var rows=jdbc.queryForList("""
            SELECT audit_id AS auditId,actor_account_id AS actorAccountId,CONVERT(varchar(23),occurred_at,126)+'Z' AS occurredAt,
              action,reason,before_data_json AS beforeDataJson,after_data_json AS afterDataJson
            FROM dbo.audit_logs a WHERE target_table=? AND target_record_key=?
            """+scopeFilter+"""
            ORDER BY audit_id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
            """,targetTable,Long.toString(recordId),paging.getOffset(),size);
        return new PageImpl<>(rows.stream().map(row -> policy.row(targetTable, Long.toString(recordId), row)).toList(),paging,count);
    }
}
