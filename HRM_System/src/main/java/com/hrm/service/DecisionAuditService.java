package com.hrm.service;

import java.sql.Timestamp;
import java.time.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.json.JsonMapper;

/**
 * Service ghi nhận và truy xuất lịch sử kiểm toán (audit log) cho các thao tác trên quyết định nhân sự ({@code employee_decisions}).
 * {@code @Service} đăng ký bean tầng nghiệp vụ trong Spring container.
 */
@Service
public class DecisionAuditService {
    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final Clock clock;
    /**
     * Khởi tạo service kiểm toán quyết định với {@code JdbcTemplate}, {@code JsonMapper} và đồng hồ hệ thống.
     *
     * @param jdbc đối tượng thực thi truy vấn SQL trực tiếp
     * @param json bộ chuyển đổi đối tượng sang chuỗi JSON
     * @param clock đồng hồ lấy thời điểm ghi log
     */
    public DecisionAuditService(JdbcTemplate jdbc,JsonMapper json,Clock clock) {
        this.jdbc=jdbc;this.json=json;this.clock=clock;
    }
    /**
     * Chức năng: Truy vấn lịch sử thao tác kiểm toán của một quyết định nhân sự theo ID.
     * Đầu vào: {@code id} mã quyết định nhân sự.
     * Xử lý & Kết quả: Dùng {@code JdbcTemplate} kết nối bảng {@code dbo.audit_logs} và {@code dbo.accounts}, trả về danh sách bản ghi mới nhất trước.
     *
     * @param id mã quyết định cần xem lịch sử
     * @return danh sách các dòng lịch sử kiểm toán
     */
    public java.util.List<java.util.Map<String,Object>> history(long id){return jdbc.queryForList("SELECT CONVERT(varchar(23),l.occurred_at,126) occurredAt,l.action,l.reason,a.username actor FROM dbo.audit_logs l LEFT JOIN dbo.accounts a ON a.account_id=l.actor_account_id WHERE l.target_table='employee_decisions' AND l.target_record_key=? ORDER BY l.audit_id DESC",Long.toString(id));}
    /**
     * Chức năng: Ghi một bản ghi nhật ký kiểm toán khi tạo, sửa hoặc duyệt quyết định nhân sự.
     * Đầu vào / Annotation: {@code @Transactional(propagation = Propagation.MANDATORY)} bắt buộc hàm phải chạy bên trong một giao dịch có sẵn.
     * Xử lý & Kết quả: Tuần tự hóa dữ liệu {@code before}/{@code after} sang JSON qua {@code JsonMapper} và chèn vào bảng {@code dbo.audit_logs}.
     *
     * @param actorId ID tài khoản thực hiện thao tác
     * @param decisionId ID quyết định nhân sự bị tác động
     * @param action loại hành động kiểm toán
     * @param reason lý do thực hiện thao tác
     * @param before trạng thái dữ liệu trước thay đổi
     * @param after trạng thái dữ liệu sau thay đổi
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void record(Long actorId,Long decisionId,String action,String reason,Object before,Object after) {
        jdbc.update("""
            insert into dbo.audit_logs
            (actor_account_id,occurred_at,action,target_table,target_record_key,reason,before_data_json,after_data_json)
            values (?,?,?,'employee_decisions',?,?,?,?)
            """,actorId,Timestamp.valueOf(LocalDateTime.now(clock)),action,decisionId.toString(),reason,
            before==null?null:json.writeValueAsString(before),after==null?null:json.writeValueAsString(after));
    }
}