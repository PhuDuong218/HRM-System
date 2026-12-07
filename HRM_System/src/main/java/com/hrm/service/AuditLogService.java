package com.hrm.service;

import java.time.*;
import java.util.*;
import com.hrm.dto.AuditEvent;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.json.JsonMapper;

/** XA-14: one transactional, UTC, append-only writer for every module. */
/**
 * Service ghi nhật ký kiểm toán (Audit Log) dùng chung cho toàn bộ các phân hệ trong hệ thống HRM.
 * Hoạt động theo nguyên tắc chỉ ghi nối thêm (append-only), lưu thời gian chuẩn UTC và chạy trong cùng transaction nghiệp vụ.
 * Annotation {@code @Service} đăng ký bean dịch vụ dùng {@code JdbcTemplate} và {@code Clock}.
 */
@Service
public class AuditLogService {
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final JsonMapper json=JsonMapper.builder().build();
    /**
     * Khởi tạo {@code AuditLogService} với {@code JdbcTemplate} và đồng hồ nghiệp vụ được chỉ định qua {@code @Qualifier("hrmBusinessClock")}.
     */
    public AuditLogService(JdbcTemplate jdbc,@Qualifier("hrmBusinessClock") Clock clock){this.jdbc=jdbc;this.clock=clock;}
    /**
     * Chức năng: Chuyển đổi dữ liệu snapshot trước/sau thành chuỗi JSON chuẩn và tự động che các trường nhạy cảm.
     * Đầu vào: {@code value} - đối tượng Java hoặc chuỗi JSON cần lưu vào audit log.
     * Xử lý & Kết quả: Kiểm tra cú pháp nếu đầu vào là chuỗi JSON, gọi {@link #redact(Object)} để che thông tin mật,
     * rồi tuần tự hóa thành chuỗi JSON (trả về {@code null} nếu {@code value == null}).
     */
    public String safeJson(Object value) {
        if(value==null)return null;
        Object tree=json.convertValue(value,Object.class);
        if(value instanceof String text) {
            try { tree=json.readValue(text,Object.class); }
            catch(RuntimeException ex) { throw new IllegalArgumentException("Audit snapshots must be structured JSON",ex); }
        }
        return json.writeValueAsString(redact(tree));
    }
    /**
     * Chức năng: Đệ quy duyệt qua cây dữ liệu Map/Collection để ẩn giá trị của các trường bảo mật.
     * Đầu vào: {@code value} - nút dữ liệu JSON đã được chuyển đổi sang Map/Collection/kiểu cơ bản.
     * Xử lý & Kết quả: Thay thế giá trị các khóa liên quan đến {@code password}, {@code secret}, {@code token},
     * {@code authorization}, {@code cookie} bằng {@code "[REDACTED]"} nhằm tránh lộ thông tin nhạy cảm trong log.
     */
    private Object redact(Object value) {
        if(value instanceof Map<?,?> map){
            var clean=new LinkedHashMap<String,Object>();
            map.forEach((key,item)->{
                String name=key.toString();String normalized=name.replaceAll("[^A-Za-z0-9]","").toLowerCase(Locale.ROOT);
                boolean secret=normalized.contains("password")||normalized.contains("secret")||normalized.contains("token")||normalized.equals("authorization")||normalized.equals("cookie");
                clean.put(name,secret?"[REDACTED]":redact(item));
            });return clean;
        }
        if(value instanceof Collection<?> values)return values.stream().map(this::redact).toList();
        return value;
    }
    /**
     * Chức năng: Ghi một bản ghi sự kiện kiểm toán vào bảng {@code dbo.audit_logs}.
     * Đầu vào / Annotation: {@code @Transactional(propagation=Propagation.MANDATORY)} bắt buộc phương thức phải chạy
     * bên trong một transaction nghiệp vụ đang mở để log và dữ liệu đồng bộ commit/rollback; nhận {@link AuditEvent}.
     * Xử lý & Kết quả: Ưu tiên đọc lý do từ HTTP header {@code X-Change-Reason} (giải mã Base64 UTF-8), kiểm tra định dạng
     * {@code action}, {@code targetTable}, {@code targetRecordKey}, độ dài lý do, sau đó chèn bản ghi kèm {@code correlation_id}.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void record(AuditEvent event) {
        String reason=event.reason();
        var attributes=org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        // Nếu gọi trong ngữ cảnh HTTP request và có header X-Change-Reason thì giải mã Base64 lấy lý do thao tác
        if(attributes instanceof org.springframework.web.context.request.ServletRequestAttributes web){
            String encoded=web.getRequest().getHeader("X-Change-Reason");
            if(encoded!=null){try{reason=new String(Base64.getDecoder().decode(encoded),java.nio.charset.StandardCharsets.UTF_8);}catch(IllegalArgumentException ex){throw PersonnelWorkflowSupport.bad("Lý do thay đổi chưa hợp lệ");}
                if(reason.isBlank()||reason.length()>1000)throw PersonnelWorkflowSupport.bad("Lý do bắt buộc, tối đa 1000 ký tự");}
        }
        // Ràng buộc chặt chẽ định dạng actor, mã hành động, tên bảng đích, khóa bản ghi và độ dài lý do trước khi ghi DB
        if(event.actorAccountId()!=null&&event.actorAccountId()<=0)throw new IllegalArgumentException("Invalid audit actor");
        if(event.action()==null||!event.action().matches("[A-Z][A-Z0-9_]{0,99}")||event.targetTable()==null
            ||!event.targetTable().matches("[a-z][a-z0-9_]{0,127}")||event.targetRecordKey()==null||event.targetRecordKey().isBlank()||event.targetRecordKey().length()>100)
            throw new IllegalArgumentException("Invalid audit target/action");
        if(reason!=null&&reason.length()>1000)throw new IllegalArgumentException("Audit reason exceeds 1000 characters");
        jdbc.update("""
            INSERT dbo.audit_logs(actor_account_id,occurred_at,action,target_table,target_record_key,reason,before_data_json,after_data_json,correlation_id)
            VALUES(?,?,?,?,?,?,?,?,?)
            """,event.actorAccountId(),LocalDateTime.now(clock.withZone(ZoneOffset.UTC)),event.action(),event.targetTable(),event.targetRecordKey(),
            reason,safeJson(event.before()),safeJson(event.after()),com.hrm.util.AuditCorrelation.current());
    }
}
