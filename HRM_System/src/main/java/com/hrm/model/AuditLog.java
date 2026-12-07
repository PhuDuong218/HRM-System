
package com.hrm.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Thực thể ánh xạ bảng nhật ký kiểm toán ({@code audit_logs}) trong hệ thống HRM.
 * Lưu vết các thao tác nghiệp vụ quan trọng (tác động dữ liệu, xuất báo cáo...) phục vụ tra cứu và kiểm tra.
 * Sử dụng {@code @Entity} và {@code @Table} để khai báo ánh xạ bảng với JPA/Hibernate.
 */
@Entity
@Table(name = "audit_logs")
public class AuditLog {

    // Khóa chính tự tăng (IDENTITY) của bản ghi nhật ký
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "audit_id")
    private Long auditId;

    // ID tài khoản người dùng thực hiện hành động
    @Column(name = "actor_account_id")
    private Long actorAccountId;

    // Thời điểm phát sinh sự kiện; insertable/updatable = false để database tự điền mặc định
    @Column(name = "occurred_at", insertable = false, updatable = false)
    private LocalDateTime occurredAt;

    // Mã/tên hành động nghiệp vụ được ghi nhận (ví dụ: CREATE, UPDATE, REPORT_EXPORT_GENERATED)
    @Column(name = "action", nullable = false, length = 100)
    private String action;

    // Tên bảng dữ liệu đích chịu tác động của hành động
    @Column(name = "target_table", nullable = false, length = 128)
    private String targetTable;

    // Khóa hoặc mã định danh của bản ghi/đối tượng bị tác động
    @Column(name = "target_record_key", nullable = false, length = 100)
    private String targetRecordKey;

    // Lý do thực hiện hoặc thông tin chi tiết bổ sung (ví dụ: bộ lọc báo cáo)
    @Column(name = "reason", length = 1000)
    private String reason;

    // Mã UUID dùng để liên kết, truy vết các thao tác trong cùng một phiên/yêu cầu xử lý
    @Column(name = "correlation_id")
    private UUID correlationId;

    /**
     * Chức năng: Constructor mặc định không tham số dành cho JPA/Hibernate khởi tạo entity.
     */
    protected AuditLog() {
    }

    /**
     * Chức năng: Khởi tạo bản ghi nhật ký kiểm toán cho thao tác tác động lên một bản ghi dữ liệu cụ thể.
     * Đầu vào: {@code actorAccountId} (người thực hiện), {@code action} (hành động), {@code targetTable} (bảng đích),
     * {@code targetRecordId} (ID bản ghi đích) và {@code reason} (lý do thực hiện).
     * Xử lý & Kết quả: Chuyển {@code targetRecordId} thành chuỗi lưu vào {@code targetRecordKey} và tự sinh {@code correlationId} bằng {@link UUID#randomUUID()}.
     */
    public AuditLog(
            Long actorAccountId,
            String action,
            String targetTable,
            Long targetRecordId,
            String reason) {

        this.actorAccountId = actorAccountId;
        this.action = action;
        this.targetTable = targetTable;
        this.targetRecordKey = String.valueOf(targetRecordId);
        this.reason = reason;
        this.correlationId = UUID.randomUUID();
    }

    // Tao audit log cho chuc nang xuat bao cao
    /**
     * Chức năng: Phương thức factory tạo bản ghi nhật ký kiểm toán cho chức năng xuất báo cáo Excel.
     * Đầu vào: {@code actorAccountId} (người xuất), {@code reportCode} (mã báo cáo), {@code targetTable} (bảng dữ liệu nguồn)
     * và {@code effectiveFilters} (chuỗi điều kiện lọc đã áp dụng).
     * Xử lý & Kết quả: Gán hành động {@code REPORT_EXPORT_GENERATED}, ghép định dạng {@code format=XLSX} cùng bộ lọc vào {@code reason},
     * tự sinh {@code correlationId} và trả về đối tượng {@link AuditLog} hoàn chỉnh.
     */
    public static AuditLog forReportExport(
            Long actorAccountId,
            String reportCode,
            String targetTable,
            String effectiveFilters) {

        AuditLog log = new AuditLog();

        log.actorAccountId = actorAccountId;

        // Ghi nhan viec tao bao cao thanh cong.
        // Khong dam bao client da nhan duoc file.
        log.action = "REPORT_EXPORT_GENERATED";

        log.targetTable = targetTable;
        log.targetRecordKey = reportCode;
        log.reason = "format=XLSX; " + effectiveFilters;
        log.correlationId = UUID.randomUUID();

        return log;
    }
}
