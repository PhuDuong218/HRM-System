package com.hrm.service;

import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Service hạ tầng dùng chung cho các luồng nghiệp vụ nhân sự: cung cấp đồng hồ nghiệp vụ,
 * cơ chế khóa đồng thời cấp transaction trên SQL Server, ghi nhận audit log và tạo ngoại lệ HTTP chuẩn.
 * {@code @Service}: đánh dấu bean tầng dịch vụ dùng chung.
 */
@Service
public class PersonnelWorkflowSupport {
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final AuditLogService audit;
    private final JsonMapper json=JsonMapper.builder().build();
    /** Khởi tạo service với {@link JdbcTemplate}, bean đồng hồ nghiệp vụ {@code hrmBusinessClock} và {@link AuditLogService}. */
    public PersonnelWorkflowSupport(JdbcTemplate jdbc,@Qualifier("hrmBusinessClock") Clock clock,AuditLogService audit) { this.jdbc=jdbc;this.clock=clock;this.audit=audit; }
    /**
     * Chức năng: Lấy ngày hiện tại theo đồng hồ nghiệp vụ {@code hrmBusinessClock}.
     * Kết quả: Đối tượng {@link LocalDate} của ngày nghiệp vụ hiện hành.
     */
    public LocalDate today(){return LocalDate.now(clock);}
    /**
     * Chức năng: Lấy thời điểm hiện tại theo múi giờ UTC để lưu dấu vết thời gian chuẩn trong cơ sở dữ liệu.
     * Kết quả: Đối tượng {@link LocalDateTime} theo UTC.
     */
    public LocalDateTime utc(){return LocalDateTime.now(clock.withZone(ZoneOffset.UTC));}
    /**
     * Chức năng: Lấy ngày giờ hiện tại theo múi giờ của đồng hồ nghiệp vụ.
     * Kết quả: Đối tượng {@link LocalDateTime} hiện tại.
     */
    public LocalDateTime localNow(){return LocalDateTime.now(clock);}
    /**
     * Chức năng: Xin khóa độc quyền ở mức transaction trên SQL Server để tuần tự hóa các thao tác nghiệp vụ nhân sự nhạy cảm.
     * Annotation: {@code @Transactional(propagation=Propagation.MANDATORY)} yêu cầu phải đang nằm trong một giao dịch hoạt động.
     * Xử lý & Kết quả: Gọi thủ tục {@code sys.sp_getapplock} cho tài nguyên {@code HRM_G2_WORKFLOW} (chờ tối đa 10 giây); ném lỗi 409 {@code CONFLICT} nếu không giữ được khóa.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void lock() {
        jdbc.queryForList("SELECT TOP(1) department_id FROM dbo.departments");
        // Xin khóa ứng dụng độc quyền cấp transaction để tránh xung đột ghi đồng thời
        Integer result=jdbc.queryForObject("""
            DECLARE @r int; EXEC @r=sys.sp_getapplock @Resource=N'HRM_G2_WORKFLOW',
              @LockMode='Exclusive',@LockOwner='Transaction',@LockTimeout=10000; SELECT @r;
            """,Integer.class);
        if(result==null||result<0) throw conflict("Nghiệp vụ nhân sự đang được xử lý, vui lòng thử lại");
    }
    /**
     * Chức năng: Ghi nhật ký kiểm toán ({@link AuditLogService}) cho các thay đổi dữ liệu nhân sự trong cùng transaction.
     * Đầu vào / Annotation: {@code actor} ID tài khoản thao tác, {@code action} hành động, {@code table} tên bảng, {@code id} khóa bản ghi, {@code reason} lý do, {@code before}/{@code after} snapshot; {@code @Transactional(propagation=Propagation.MANDATORY)}.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void audit(Long actor,String action,String table,long id,String reason,Object before,Object after) {
        audit.record(new com.hrm.dto.AuditEvent(actor,action,table,Long.toString(id),reason,before,after));
    }
    /** Tạo ngoại lệ HTTP 409 {@code CONFLICT} với thông báo lỗi xung đột nghiệp vụ. */
    public static ResponseStatusException conflict(String m){return new ResponseStatusException(HttpStatus.CONFLICT,m);}
    /** Tạo ngoại lệ HTTP 400 {@code BAD_REQUEST} với thông báo lỗi dữ liệu đầu vào không hợp lệ. */
    public static ResponseStatusException bad(String m){return new ResponseStatusException(HttpStatus.BAD_REQUEST,m);}
}
