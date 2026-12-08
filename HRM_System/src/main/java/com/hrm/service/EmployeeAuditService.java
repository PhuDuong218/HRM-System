package com.hrm.service;

import java.util.*;
import com.hrm.dto.AuditEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

/**
 * Service cầu nối ghi nhật ký kiểm toán (audit log) cho các thao tác hồ sơ nhân viên và danh mục.
 * @Service đánh dấu bean tầng nghiệp vụ; ủy quyền lưu log chuẩn hóa cho AuditLogService.
 */
/** Compatibility facade used by existing employee services; shared writer enforces the audit contract. */
@Service
public class EmployeeAuditService {
    private final AuditLogService audit;
    /**
     * Chức năng: Khởi tạo service với AuditLogService dùng chung.
     */
    public EmployeeAuditService(AuditLogService audit){this.audit=audit;}
    /**
     * Chức năng: Ghi log cập nhật hồ sơ nhân viên có kèm lý do bắt buộc.
     * Đầu vào / Annotation: actor (ID người thực hiện), id (ID nhân viên), before/after (dữ liệu trước-sau), reason (lý do); Propagation.MANDATORY yêu cầu chạy trong transaction sẵn có.
     * Xử lý & Kết quả: Gọi recordReason() với mã hành động EMPLOYEE_PROFILE_UPDATE.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void recordProfileUpdate(Long actor,Long id,Map<String,String> before,Map<String,String> after,String reason){recordReason("EMPLOYEE_PROFILE_UPDATE",actor,id,before,after,reason);}
    /**
     * Chức năng: Ghi log cập nhật thông tin liên hệ nhân viên có kèm lý do bắt buộc.
     * Đầu vào / Annotation: actor (ID người thực hiện), id (ID nhân viên), before/after, reason; Propagation.MANDATORY.
     * Xử lý & Kết quả: Gọi recordReason() với mã hành động EMPLOYEE_CONTACT_UPDATE.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void recordContactUpdate(Long actor,Long id,Map<String,String> before,Map<String,String> after,String reason){recordReason("EMPLOYEE_CONTACT_UPDATE",actor,id,before,after,reason);}
    /**
     * Chức năng: Kiểm tra lý do hợp lệ và ghi nhật ký khi dữ liệu có thay đổi thực tế.
     * Đầu vào: action (mã hành động), actor, id (ID nhân viên), before/after, reason.
     * Xử lý & Kết quả: Bắt buộc reason không rỗng và <= 1000 ký tự; nếu before khác after thì gọi audit.record().
     */
    private void recordReason(String action,Long actor,Long id,Map<String,String> before,Map<String,String> after,String reason){
        // Lý do thay đổi là bắt buộc và giới hạn tối đa 1000 ký tự
        if(reason==null||reason.isBlank()||reason.length()>1000)throw PersonnelWorkflowSupport.bad("Lý do bắt buộc, tối đa 1000 ký tự");
        if(!before.equals(after))audit.record(new AuditEvent(actor,action,"employees",id.toString(),reason.trim(),before,after));
    }
    /**
     * Chức năng: Hàm nội bộ kiểm tra hợp lệ actor/id và ghi nhận sự kiện thay đổi vào AuditLogService.
     * Đầu vào: action (mã hành động), table (tên bảng), actor, id (ID bản ghi), before/after.
     * Xử lý & Kết quả: Bỏ qua nếu dữ liệu không đổi, ngược lại ghi AuditEvent thông qua audit.record().
     */
    private void change(String action,String table,Long actor,Long id,Map<String,String> before,Map<String,String> after) {
        // Yêu cầu phải xác định rõ người thực hiện và đối tượng bị tác động
        if(actor==null||actor<=0||id==null||id<=0)throw new IllegalArgumentException("Phải xác định tài khoản và đối tượng thực hiện");
        Objects.requireNonNull(before);Objects.requireNonNull(after);
        if(before.equals(after))return;
        audit.record(new AuditEvent(actor,action,table,id.toString(),null,before,after));
    }
    /**
     * Chức năng: Ghi log cập nhật hồ sơ nhân viên (không kèm lý do).
     * Đầu vào / Annotation: actor, id, before, after; Propagation.MANDATORY.
     * Xử lý & Kết quả: Ủy quyền cho change() với hành động EMPLOYEE_PROFILE_UPDATE trên bảng employees.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void recordProfileUpdate(Long actor,Long id,Map<String,String> before,Map<String,String> after){change("EMPLOYEE_PROFILE_UPDATE","employees",actor,id,before,after);}
    /**
     * Chức năng: Ghi log điều chuyển nhân viên (không kèm lý do).
     * Đầu vào / Annotation: actor, id, before, after; Propagation.MANDATORY.
     * Xử lý & Kết quả: Ủy quyền cho change() với hành động EMPLOYEE_TRANSFER trên bảng employees.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void recordTransfer(Long actor,Long id,Map<String,String> before,Map<String,String> after){change("EMPLOYEE_TRANSFER","employees",actor,id,before,after);}
    /**
     * Chức năng: Ghi log điều chuyển nhân viên có đính kèm lý do.
     * Đầu vào / Annotation: actor, id, before, after, reason; Propagation.MANDATORY.
     * Xử lý & Kết quả: Gọi trực tiếp audit.record() tạo AuditEvent với hành động EMPLOYEE_TRANSFER.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void recordTransferWithReason(Long actor,Long id,Map<String,String> before,Map<String,String> after,String reason){
        audit.record(new AuditEvent(actor,"EMPLOYEE_TRANSFER","employees",id.toString(),reason,before,after));
    }
    /**
     * Chức năng: Ghi log cập nhật thông tin liên hệ nhân viên (không kèm lý do).
     * Đầu vào / Annotation: actor, id, before, after; Propagation.MANDATORY.
     * Xử lý & Kết quả: Ủy quyền cho change() với hành động EMPLOYEE_CONTACT_UPDATE trên bảng employees.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void recordContactUpdate(Long actor,Long id,Map<String,String> before,Map<String,String> after){change("EMPLOYEE_CONTACT_UPDATE","employees",actor,id,before,after);}
    /**
     * Chức năng: Ghi log khi nhân viên nghỉ việc/chấm dứt hợp đồng.
     * Đầu vào / Annotation: actor, id, before, after; Propagation.MANDATORY.
     * Xử lý & Kết quả: Ủy quyền cho change() với hành động EMPLOYEE_TERMINATE trên bảng employees.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void recordTermination(Long actor,Long id,Map<String,String> before,Map<String,String> after){change("EMPLOYEE_TERMINATE","employees",actor,id,before,after);}
    /**
     * Chức năng: Ghi log khi tạo mới hồ sơ nhân viên.
     * Đầu vào / Annotation: actor, id, after (trạng thái ban đầu); Propagation.MANDATORY.
     * Xử lý & Kết quả: Ủy quyền cho change() với before rỗng và hành động EMPLOYEE_CREATE.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void recordCreation(Long actor,Long id,Map<String,String> after){change("EMPLOYEE_CREATE","employees",actor,id,Map.of(),after);}
    /**
     * Chức năng: Ghi log thao tác tạo, sửa hoặc ngừng hoạt động trên danh mục phòng ban/chức vụ.
     * Đầu vào / Annotation: table (departments/positions), action (mã hành động hợp lệ), actor, id, before, after; Propagation.MANDATORY.
     * Xử lý & Kết quả: Kiểm tra tính hợp lệ của cặp table và action, sau đó gọi change() để lưu log.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void recordCatalog(String table,String action,Long actor,Long id,Map<String,String> before,Map<String,String> after){
        // Chỉ chấp nhận audit log cho bảng departments hoặc positions với các action CREATE/UPDATE/DEACTIVATE tương ứng
        if(!("departments".equals(table)&&action.matches("DEPARTMENT_(CREATE|UPDATE|DEACTIVATE)"))&&!("positions".equals(table)&&action.matches("POSITION_(CREATE|UPDATE|DEACTIVATE)")))throw new IllegalArgumentException("Invalid catalog audit");
        change(action,table,actor,id,before,after);
    }
}
