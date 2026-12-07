package com.hrm.dto;

/** Shared module contract. Null actor is reserved for an explicit background system operation. */
/**
 * DTO (Record) chuẩn hóa sự kiện ghi nhật ký kiểm toán (Audit Log) dùng chung giữa các module.
 * Lưu thông tin tài khoản thao tác (actorAccountId, null nếu là tác vụ hệ thống chạy nền),
 * hành động (action), bảng/khóa bản ghi bị tác động (targetTable, targetRecordKey),
 * lý do thực hiện (reason) và trạng thái dữ liệu trước/sau thay đổi (before, after).
 */
public record AuditEvent(Long actorAccountId,String action,String targetTable,String targetRecordKey,
                         String reason,Object before,Object after) {}
