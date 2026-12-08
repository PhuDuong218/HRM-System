package com.hrm.service;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import com.hrm.security.AuditActor;

/**
 * Service ghi nhận và kiểm tra nhật ký kiểm toán (audit logs) cho các nghiệp vụ hệ thống
 * thông qua JdbcTemplate trực tiếp vào bảng dbo.audit_logs.
 */
@Service
public class BusinessAuditService {
    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final Clock clock;

    /**
     * Khởi tạo service với JdbcTemplate thao tác SQL, JsonMapper tuần tự hóa snapshot và Clock lấy thời gian hệ thống.
     */
    public BusinessAuditService(JdbcTemplate jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    /**
     * Chức năng: Kiểm tra một bản ghi nghiệp vụ đã từng phát sinh hành động audit cụ thể hay chưa.
     * Đầu vào: tên bảng (table), khóa bản ghi (id) và mã hành động (action).
     * Xử lý & Kết quả: Truy vấn đếm số bản ghi trong dbo.audit_logs và trả về true nếu lớn hơn 0.
     */
    public boolean hasAction(String table, Long id, String action) {
        Long count = jdbc.queryForObject("""
                select count_big(*) from dbo.audit_logs
                where target_table=? and target_record_key=? and action=?
                """, Long.class, table, id.toString(), action);
        return count != null && count > 0;
    }

    /**
     * Chức năng: Ghi một bản ghi nhật ký thao tác kèm dữ liệu snapshot trước/sau dạng JSON.
     * Annotation: @Transactional(propagation = Propagation.MANDATORY) bắt buộc phải chạy bên trong
     * một transaction nghiệp vụ sẵn có để audit và dữ liệu nghiệp vụ cùng thành công hoặc cùng rollback.
     * Xử lý & Kết quả: Lấy actor từ AuditActor, chuyển before/after sang JSON và chèn vào dbo.audit_logs.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(
            String table,
            Long id,
            String action,
            String reason,
            Object before,
            Object after) {

        Long actorAccountId = AuditActor.currentAccountIdOrNull();

        jdbc.update("""
                insert into dbo.audit_logs
                  (actor_account_id, occurred_at, action, target_table,
                   target_record_key, reason, before_data_json, after_data_json)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                actorAccountId,
                Timestamp.valueOf(LocalDateTime.now(clock)),
                action,
                table,
                id.toString(),
                reason,
                before == null ? null : json.writeValueAsString(before),
                after == null ? null : json.writeValueAsString(after));
    }
}