package com.hrm.service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import com.hrm.security.AuditActor;

/**
 * Service chuyên trách truy vấn lịch sử và ghi nhận nhật ký audit cho hợp đồng lao động (bảng contracts).
 */
@Service
public class ContractAuditService {
    private final JdbcTemplate jdbc;

    /**
     * Khởi tạo service với JdbcTemplate để thao tác trực tiếp trên bảng dbo.audit_logs.
     */
    public ContractAuditService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * DTO bất biến đại diện cho một dòng lịch sử tác động hợp đồng (mã audit, thời điểm, hành động, người thực hiện, lý do).
     */
    public record HistoryEntry(long auditId, String occurredAt, String action, String actor, String reason) {}

    /**
     * Chức năng: Truy vấn danh sách lịch sử các thao tác audit của một hợp đồng lao động.
     * Đầu vào: id của hợp đồng.
     * Xử lý & Kết quả: Kết nối dbo.audit_logs với dbo.accounts để lấy username người thực hiện,
     * sắp xếp mới nhất trước và trả về danh sách HistoryEntry.
     */
    public java.util.List<HistoryEntry> history(Long id) {
        return jdbc.query("""
                SELECT l.audit_id, CONVERT(varchar(23), l.occurred_at, 126) AS occurred_at,
                       l.action, a.username AS actor, l.reason
                FROM dbo.audit_logs l
                LEFT JOIN dbo.accounts a ON a.account_id = l.actor_account_id
                WHERE l.target_table = 'contracts' AND l.target_record_key = ?
                ORDER BY l.occurred_at DESC, l.audit_id DESC
                """, (rs, row) -> new HistoryEntry(rs.getLong("audit_id"), rs.getString("occurred_at"),
                        rs.getString("action"), rs.getString("actor"), rs.getString("reason")), id.toString());
    }

    /**
     * Chức năng: Kiểm tra hợp đồng đã từng phát sinh sự kiện gia hạn (CONTRACT_RENEW) hay chưa.
     * Đầu vào: id của hợp đồng cần kiểm tra.
     * Kết quả: Trả về true nếu tồn tại ít nhất một bản ghi CONTRACT_RENEW trong audit_logs.
     */
    public boolean hasRenewal(Long id) {
        Long count = jdbc.queryForObject("""
                select count_big(*) from dbo.audit_logs
                where target_table = 'contracts'
                  and target_record_key = ? and action = 'CONTRACT_RENEW'
                """, Long.class, id.toString());
        return count != null && count > 0;
    }

    /**
     * Chức năng: Ghi nhận một sự kiện audit mới cho hợp đồng kèm dữ liệu JSON trước và sau thay đổi.
     * Annotation: @Transactional(propagation = Propagation.MANDATORY) bắt buộc chạy trong transaction
     * nghiệp vụ hợp đồng đang mở để đảm bảo tính toàn vẹn dữ liệu.
     * Xử lý & Kết quả: Lấy ID tài khoản thao tác từ AuditActor và chèn bản ghi vào dbo.audit_logs.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(
            String action,
            Long id,
            String reason,
            String beforeJson,
            String afterJson) {

        Long actorAccountId = AuditActor.currentAccountIdOrNull();

        jdbc.update("""
                insert into dbo.audit_logs
                    (actor_account_id, occurred_at, action, target_table,
                     target_record_key, reason, before_data_json, after_data_json)
                values (?, ?, ?, 'contracts', ?, ?, ?, ?)
                """,
                actorAccountId,
                Timestamp.valueOf(LocalDateTime.now()),
                action,
                id.toString(),
                reason,
                beforeJson,
                afterJson);
    }
}