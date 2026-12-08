package com.hrm.service;

import java.time.*;
import java.util.*;
import com.hrm.dto.*;
import com.hrm.model.EmployeeAssignment;
import com.hrm.repository.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service điều phối luồng điều chuyển phòng ban/chức vụ cho nhân viên, đồng bộ mã nhân viên và ghi nhận nhật ký audit.
 * {@code @Service} đánh dấu bean nghiệp vụ được Spring quản lý.
 */
@Service
public class EmployeeTransferAuditService {
    @org.springframework.beans.factory.annotation.Autowired private EmployeeCodeService employeeCodes;
    private final EmployeeAssignmentRepository assignments;
    private final EmployeeAssignmentService service;
    private final EmployeeAuditService audit;
    private final AssignmentGuardService guard;
    private final Clock clock;
    private final EmployeeRepository employees;

    /**
     * Chức năng: Khởi tạo service với các repository, service phân công, audit, khóa đồng thời và đồng hồ nghiệp vụ.
     * Đầu vào / Annotation: {@code @Qualifier("hrmBusinessClock")} chỉ định bean {@code Clock} chuẩn nghiệp vụ của hệ thống.
     * Xử lý & Kết quả: Gán các dependency cần thiết để thực thi điều chuyển an toàn.
     */
    public EmployeeTransferAuditService(EmployeeAssignmentRepository assignments,
            EmployeeAssignmentService service, EmployeeAuditService audit,
            AssignmentGuardService guard, @Qualifier("hrmBusinessClock") Clock clock, EmployeeRepository employees) {
        this.assignments=assignments; this.service=service; this.audit=audit; this.guard=guard; this.clock=clock;
        this.employees=employees;
    }

    /**
     * Chức năng: Thực hiện điều chuyển nhân viên sang phòng ban/chức vụ mới, đồng bộ mã nhân viên và ghi audit (kèm lý do nếu có).
     * Đầu vào / Annotation: {@code employeeId}, {@code request} (thông tin điều chuyển), {@code actor} (ID tài khoản thực hiện); {@code @Transactional} bảo đảm nguyên tử toàn bộ quá trình.
     * Xử lý & Kết quả: Kiểm tra tài khoản và lý do, khóa timeline và bản ghi nhân viên, xác minh có đúng 1 phân công hiện tại, gọi {@code EmployeeAssignmentService.transferEmployee}, cập nhật {@code updatedBy/createdBy}, đồng bộ mã nhân viên qua {@code EmployeeCodeService} và ghi audit trước khi trả về {@code EmployeeAssignmentDTO}.
     */
    @Transactional
    public EmployeeAssignmentDTO transfer(Long employeeId, EmployeeTransferRequestDTO request, Long actor) {
        // Kiểm tra định danh người thao tác và tính hợp lệ của lý do nếu client có truyền.
        if(actor==null || actor<=0) throw new IllegalArgumentException("Thiếu tài khoản điều chuyển");
        if(request.reason()!=null && request.reason().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Phải nhập lý do điều chuyển hợp lệ");
        // Khóa dòng thời gian phân công và bản ghi nhân viên trước khi đọc/ghi điều chuyển.
        guard.lockTimeline();
        employees.findByIdForUpdate(employeeId).orElseThrow(()->new com.hrm.exception.ResourceNotFoundException("Không tìm thấy nhân viên: "+employeeId));
        var current=assignments.findCurrentAssignments(employeeId,LocalDate.now(clock));
        // Đảm bảo dữ liệu nhất quán: tại thời điểm điều chuyển chỉ được có đúng 1 phân công đang hiệu lực.
        if(current.size()!=1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Nhân viên phải có đúng một phân công hiện tại");
        }
        var old=current.get(0);
        employeeCodes.track(employeeId,old.getPosition().getPositionId());
        var before=snapshot(old);
        var result=service.transferEmployee(employeeId,request);
        old.setUpdatedBy(actor);
        var next=assignments.findById(result.assignmentId()).orElseThrow();
        next.setCreatedBy(actor);
        assignments.flush();
        // Đồng bộ lại mã nhân viên nếu chức vụ mới làm thay đổi tiền tố mã, sau đó ghi log audit.
        employeeCodes.sync(next.getEmployee(),actor,request.reason());
        if(request.reason()==null) audit.recordTransfer(actor,employeeId,before,snapshot(next));
        else audit.recordTransferWithReason(actor,employeeId,before,snapshot(next),request.reason().trim());
        return result;
    }

    /**
     * Chức năng: Trích xuất thông tin chính của một phân công công tác để lưu dữ liệu trước/sau trong audit log.
     * Đầu vào: {@code assignment} là bản ghi phân công cần chụp thông tin.
     * Xử lý & Kết quả: Lưu mã nhân viên, chức vụ, phòng ban và khoảng thời gian hiệu lực vào {@code LinkedHashMap} và trả về.
     */
    private Map<String,String> snapshot(EmployeeAssignment assignment) {
        Map<String,String> data=new LinkedHashMap<>();
        data.put("employeeCode",assignment.getEmployee().getEmployeeCode());
        data.put("positionName",assignment.getPosition().getPositionName());
        data.put("assignmentId",String.valueOf(assignment.getAssignmentId()));
        data.put("departmentId",String.valueOf(assignment.getDepartment().getDepartmentId()));
        data.put("positionId",String.valueOf(assignment.getPosition().getPositionId()));
        data.put("effectiveFrom",assignment.getEffectiveFrom().toString());
        data.put("effectiveTo",assignment.getEffectiveTo()==null?null:assignment.getEffectiveTo().toString());
        return data;
    }
}
