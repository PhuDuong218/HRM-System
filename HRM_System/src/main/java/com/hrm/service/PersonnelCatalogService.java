package com.hrm.service;

import java.security.Principal;
import java.util.*;
import java.util.function.*;
import com.hrm.model.*;
import jakarta.persistence.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps legacy DTOs/routes while adding authorization, actor metadata, transaction locks and audit.
 * Service điều phối thao tác ghi cho các danh mục nhân sự (trình độ, bằng cấp, loại nghỉ phép, hạn mức phép),
 * bổ sung kiểm tra quyền quản lý, khóa giao dịch, gắn dấu vết người tạo/sửa/xóa và ghi nhật ký kiểm toán.
 * {@code @Service}: đánh dấu bean nghiệp vụ được Spring quản lý.
 */
@Service
public class PersonnelCatalogService {
    /** Cấu hình ánh xạ một bảng danh mục gồm tên khóa chính, lớp Entity JPA và danh sách cột chụp snapshot. */
    private record Target(String key,Class<? extends BaseEntity> entity,String columns) {}
    /** Bảng tra cứu cố định các danh mục được phép thao tác qua service này. */
    private static final Map<String,Target> TARGETS=Map.of(
        "qualification_levels",new Target("qualification_level_id",QualificationLevel.class,"level_code,level_name,description,is_active"),
        "employee_qualifications",new Target("employee_qualification_id",EmployeeQualification.class,"employee_id,qualification_level_id,major,institution,graduation_year,certificate_number,is_primary,is_deleted"),
        "leave_types",new Target("leave_type_id",LeaveType.class,"type_code,type_name,is_paid,is_active"),
        "leave_entitlements",new Target("entitlement_id",LeaveEntitlement.class,"employee_id,leave_type_id,CONVERT(varchar(10),period_start,23) AS period_start,CONVERT(varchar(10),period_end,23) AS period_end,entitled_hours")
    );
    private final JdbcTemplate jdbc;
    private final PersonnelAccessService access;
    private final PersonnelWorkflowSupport support;
    private final EmployeeRequestService requests;
    @PersistenceContext private EntityManager em;
    /** Khởi tạo service với các thành phần truy vấn SQL, kiểm tra quyền, hỗ trợ khóa/audit và dịch vụ đơn từ. */
    public PersonnelCatalogService(JdbcTemplate jdbc,PersonnelAccessService access,PersonnelWorkflowSupport support,EmployeeRequestService requests) {
        this.jdbc=jdbc;this.access=access;this.support=support;this.requests=requests;
    }
    /**
     * Chức năng: Chụp ảnh dữ liệu hiện tại của bản ghi danh mục để lưu trạng thái trước/sau vào audit log.
     * Đầu vào: {@code table} tên bảng hợp lệ trong {@link #TARGETS} và {@code id} khóa chính bản ghi.
     * Xử lý & Kết quả: Kiểm tra động các cột mở rộng ({@code issued_date}, {@code expiry_date}, {@code rank_order}) nếu tồn tại trong DB rồi trả về map dữ liệu hoặc {@code null}.
     */
    private Object snapshot(String table,long id) {
        Target t=TARGETS.get(table);
        String columns=t.columns();
        // Bổ sung các cột mở rộng vào câu SELECT nếu schema cơ sở dữ liệu đã có cột tương ứng
        if("employee_qualifications".equals(table)&&jdbc.queryForObject("SELECT CASE WHEN COL_LENGTH('dbo.employee_qualifications','issued_date') IS NULL THEN 0 ELSE 1 END",Integer.class)==1)columns+=",issued_date,expiry_date";
        if("qualification_levels".equals(table)&&jdbc.queryForObject("SELECT CASE WHEN COL_LENGTH('dbo.qualification_levels','rank_order') IS NULL THEN 0 ELSE 1 END",Integer.class)==1)columns+=",rank_order";
        var rows=jdbc.queryForList("SELECT "+columns+" FROM dbo."+table+" WHERE "+t.key()+"=?",id);
        return rows.isEmpty()?null:rows.get(0);
    }
    /**
     * Chức năng: Xử lý thêm/sửa/xóa bằng cấp nhân viên có đồng bộ trạng thái bằng cấp chính (phiên bản không truyền lý do).
     * Đầu vào / Annotation: {@code p} người thực hiện, {@code employeeId}, {@code id} bằng cấp, {@code action}, hàm thực thi {@code operation}, hàm lấy ID {@code identify}; {@code @Transactional} gói toàn bộ trong một giao dịch.
     * Kết quả: Ủy quyền sang {@link #qualification(Principal, Long, Long, String, Supplier, ToLongFunction, String)} với {@code reason = null}.
     */
    @Transactional
    public <T> T qualification(Principal p,Long employeeId,Long id,String action,Supplier<T> operation,ToLongFunction<T> identify) {
        return qualification(p, employeeId, id, action, operation, identify, null);
    }

    /**
     * Chức năng: Cập nhật bằng cấp nhân viên kèm kiểm soát bằng cấp chính ({@code is_primary = 1}) và ghi log khi thay đổi bằng cấp chính.
     * Đầu vào / Annotation: {@code p} người thao tác, {@code employeeId}, {@code id} bằng cấp, {@code action}, {@code operation}, {@code identify}, {@code reason}; {@code @Transactional} đảm bảo khóa và audit đồng bộ.
     * Xử lý & Kết quả: Kiểm tra quyền quản lý, khóa giao dịch, thực thi {@code write(...)}, cập nhật dấu vết cho bằng cấp chính cũ nếu bị thay thế và trả về kết quả thao tác.
     */
    @Transactional
    public <T> T qualification(Principal p, Long employeeId, Long id, String action,
            Supplier<T> operation, ToLongFunction<T> identify, String reason) {
        var actor=access.manager(p);support.lock();
        Long owner=employeeId;
        // Nếu không truyền employeeId (khi sửa/xóa theo id bằng cấp) thì truy vấn ngược chủ sở hữu từ DB
        if(owner==null) {
            var ids=jdbc.queryForList("SELECT employee_id FROM dbo.employee_qualifications WHERE employee_qualification_id=?",Long.class,id);
            if(ids.isEmpty()) throw new com.hrm.exception.ResourceNotFoundException("Không tìm thấy bằng cấp");
            owner=ids.get(0);
        }
        var before=jdbc.queryForList("SELECT employee_qualification_id FROM dbo.employee_qualifications WHERE employee_id=? AND is_primary=1",Long.class,owner);
        T result=write(p,"employee_qualifications",id,action,operation,identify,reason);
        var after=jdbc.queryForList("SELECT employee_qualification_id FROM dbo.employee_qualifications WHERE employee_id=? AND is_primary=1",Long.class,owner);
        // Nếu danh sách bằng cấp chính thay đổi thì cập nhật dấu vết người sửa cho bản ghi cũ và ghi audit log riêng
        if(!before.equals(after)) {
            long key=id==null?identify.applyAsLong(result):id;
            for(Long old:before) if(old!=key) {
                EmployeeQualification previous=em.find(EmployeeQualification.class,old);
                previous.setUpdatedBy(actor.accountId());previous.setUpdatedAt(support.utc());
            }
            em.flush();
            support.audit(actor.accountId(),"EMPLOYEE_QUALIFICATION_PRIMARY_CHANGE","employee_qualifications",key,null,
                Map.of("employeeId",owner,"primaryQualificationIds",before),Map.of("employeeId",owner,"primaryQualificationIds",after));
        }
        return result;
    }
    /**
     * Chức năng: Thực thi thao tác ghi danh mục có khóa giao dịch và ghi nhận audit (phiên bản không truyền lý do).
     * Đầu vào / Annotation: {@code p}, tên bảng {@code table}, {@code id}, {@code action}, {@code operation}, {@code identify}; {@code @Transactional} chạy trong giao dịch.
     * Kết quả: Ủy quyền sang {@link #write(Principal, String, Long, String, Supplier, ToLongFunction, String)} với {@code reason = null}.
     */
    @Transactional
    public <T> T write(Principal p,String table,Long id,String action,Supplier<T> operation,ToLongFunction<T> identify) {
        return write(p,table,id,action,operation,identify,null);
    }
    /**
     * Chức năng: Thực thi thao tác thêm/sửa/xóa danh mục nhân sự trong khung kiểm soát phân quyền, khóa đồng thời, ràng buộc nghiệp vụ và audit log.
     * Đầu vào / Annotation: {@code p} quản lý thực hiện, {@code table}, {@code id} (null nếu tạo mới), {@code action}, {@code operation}, {@code identify}, {@code reason}; {@code @Transactional} đảm bảo tính nguyên tử.
     * Xử lý & Kết quả: Chụp snapshot trước khi sửa, chạy {@code operation}, gắn metadata tạo/sửa/xóa mềm, kiểm tra ràng buộc {@link LeaveEntitlement}, flush JPA và ghi audit.
     */
    @Transactional
    public <T> T write(Principal p,String table,Long id,String action,Supplier<T> operation,ToLongFunction<T> identify,String reason) {
        var actor=access.manager(p);support.lock();
        Target target=TARGETS.get(table);if(target==null) throw new IllegalArgumentException("Unsupported G2 target");
        Object before=id==null?null:snapshot(table,id);
        T result=operation.get();long key=id==null?identify.applyAsLong(result):id;
        BaseEntity entity=em.find(target.entity(),key);
        // Gắn thông tin người tạo khi thêm mới hoặc người cập nhật khi chỉnh sửa
        if(id==null) {entity.setCreatedBy(actor.accountId());entity.setCreatedAt(support.utc());}
        else {entity.setUpdatedBy(actor.accountId());entity.setUpdatedAt(support.utc());}
        // Ghi nhận dấu vết xóa mềm nếu thực thể là bằng cấp đang bị đánh dấu xóa
        if(entity instanceof EmployeeQualification q&&Boolean.TRUE.equals(q.getIsDeleted())) {q.setDeletedBy(actor.accountId());q.setDeletedAt(support.utc());}
        // Kiểm tra ràng buộc toàn vẹn cho hạn mức nghỉ phép: không giảm dưới số giờ đã dùng và không làm lọt các ngày phép đã duyệt ra ngoài kỳ
        if(entity instanceof LeaveEntitlement limit) {
            if(requests.used(key).compareTo(limit.getEntitledHours())>0) throw PersonnelWorkflowSupport.conflict("Không thể giảm hạn mức dưới số giờ đã duyệt");
            long outside=jdbc.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.g2_leave_allocations a JOIN dbo.work_schedules s ON s.schedule_id=a.schedule_id
                WHERE a.entitlement_id=? AND (s.work_date<? OR s.work_date>=?)
                """,Long.class,key,limit.getPeriodStart(),limit.getPeriodEnd());
            if(outside>0) throw PersonnelWorkflowSupport.conflict("Không thể đổi kỳ làm mất phạm vi phép đã duyệt");
        }
        em.flush();Object after=snapshot(table,key);
        support.audit(actor.accountId(),action,table,key,reason==null?null:reason.trim(),before,after);return result;
    }
}
