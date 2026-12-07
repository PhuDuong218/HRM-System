package com.hrm.service;

import java.util.LinkedHashMap;
import java.util.Map;
import com.hrm.dto.*;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service điều phối các thao tác cập nhật danh mục phòng ban và chức vụ có ghi nhận nhật ký audit.
 * Đảm bảo thay đổi dữ liệu danh mục, thông tin người thực hiện và bản ghi audit nằm trong cùng một transaction.
 */
/** Management writes: business changes, actor metadata and audit share one transaction. */
@Service
public class CatalogAuditService {
    private final DepartmentService departments;
    private final PositionService positions;
    private final DepartmentRepository departmentRepository;
    private final PositionRepository positionRepository;
    private final EmployeeAuditService audit;
    private final AssignmentGuardService guard;

    /**
     * Khởi tạo service với DepartmentService, PositionService, các repository tương ứng,
     * EmployeeAuditService để ghi nhật ký và AssignmentGuardService để khóa timeline khi sửa danh mục.
     */
    public CatalogAuditService(DepartmentService departments, PositionService positions,
            DepartmentRepository departmentRepository, PositionRepository positionRepository,
            EmployeeAuditService audit, AssignmentGuardService guard) {
        this.departments=departments; this.positions=positions;
        this.departmentRepository=departmentRepository; this.positionRepository=positionRepository;
        this.audit=audit; this.guard=guard;
    }

    /**
     * Chức năng: Xác thực bắt buộc phải có mã tài khoản thực hiện hợp lệ trước khi thao tác danh mục.
     * Đầu vào: actor (ID tài khoản). Ném IllegalArgumentException nếu thiếu hoặc không hợp lệ.
     */
    private void requireActor(Long actor) {
        if (actor == null || actor <= 0) throw new IllegalArgumentException("Thiếu tài khoản thực hiện");
    }

    /**
     * Chức năng: Tạo mới phòng ban kèm gán người tạo và ghi nhật ký audit DEPARTMENT_CREATE.
     * Annotation: @Transactional đảm bảo tạo phòng ban, cập nhật createdBy và ghi audit trong một giao dịch.
     * Xử lý & Kết quả: Gọi DepartmentService.addDepartment, gán createdBy, flush và trả về DepartmentDTO.
     */
    @Transactional
    public DepartmentDTO createDepartment(DepartmentRequestDTO request, Long actor) {
        requireActor(actor);
        var result=departments.addDepartment(request);
        var entity=departmentRepository.findById(result.getDepartmentId()).orElseThrow();
        entity.setCreatedBy(actor);
        departmentRepository.flush();
        audit.recordCatalog("departments","DEPARTMENT_CREATE",actor,result.getDepartmentId(),Map.of(),snapshot(result));
        return result;
    }

    /**
     * Chức năng: Cập nhật thông tin phòng ban và ghi nhật ký audit DEPARTMENT_UPDATE.
     * Annotation: @Transactional đảm bảo tính nhất quán dữ liệu và nhật ký khi chỉnh sửa.
     * Xử lý & Kết quả: Khóa timeline phân công qua AssignmentGuardService, chụp snapshot trước/sau,
     * gán updatedBy, gọi DepartmentService.updateDepartment và ghi audit.
     */
    @Transactional
    public DepartmentDTO updateDepartment(Long id, DepartmentRequestDTO request, Long actor) {
        requireActor(actor); guard.lockTimeline();
        var before=snapshot(departments.getDepartment(id));
        var entity=departmentRepository.findById(id).orElseThrow(()->new ResourceNotFoundException("Không tìm thấy phòng ban: "+id));
        entity.setUpdatedBy(actor);
        var result=departments.updateDepartment(id,request);
        audit.recordCatalog("departments","DEPARTMENT_UPDATE",actor,id,before,snapshot(result));
        return result;
    }

    /**
     * Chức năng: Ngừng hoạt động phòng ban và ghi nhật ký audit DEPARTMENT_DEACTIVATE.
     * Annotation: @Transactional đảm bảo khóa timeline, cập nhật trạng thái và ghi audit đồng bộ.
     * Xử lý & Kết quả: Lưu snapshot trước thay đổi, gán updatedBy, gọi DepartmentService.deleteDepartment và ghi audit.
     */
    @Transactional
    public void deactivateDepartment(Long id, Long actor) {
        requireActor(actor); guard.lockTimeline();
        var before=snapshot(departments.getDepartment(id));
        var entity=departmentRepository.findById(id).orElseThrow();
        entity.setUpdatedBy(actor);
        departments.deleteDepartment(id);
        audit.recordCatalog("departments","DEPARTMENT_DEACTIVATE",actor,id,before,snapshot(departments.getDepartment(id)));
    }

    /**
     * Chức năng: Tạo mới chức vụ kèm gán người tạo và ghi nhật ký audit POSITION_CREATE.
     * Annotation: @Transactional đảm bảo tạo chức vụ, cập nhật createdBy và ghi audit trong một giao dịch.
     * Xử lý & Kết quả: Gọi PositionService.addPosition, gán createdBy, flush và trả về PositionDTO.
     */
    @Transactional
    public PositionDTO createPosition(PositionRequestDTO request, Long actor) {
        requireActor(actor);
        var result=positions.addPosition(request);
        var entity=positionRepository.findById(result.getPositionId()).orElseThrow();
        entity.setCreatedBy(actor);
        positionRepository.flush();
        audit.recordCatalog("positions","POSITION_CREATE",actor,result.getPositionId(),Map.of(),snapshot(result));
        return result;
    }

    /**
     * Chức năng: Cập nhật thông tin chức vụ và ghi nhật ký audit POSITION_UPDATE.
     * Annotation: @Transactional đảm bảo khóa timeline, cập nhật chức vụ và ghi audit đồng bộ.
     * Xử lý & Kết quả: Chụp snapshot trước khi sửa, gán updatedBy, gọi PositionService.updatePosition, flush và ghi audit.
     */
    @Transactional
    public PositionDTO updatePosition(Long id, PositionRequestDTO request, Long actor) {
        requireActor(actor); guard.lockTimeline();
        var before=snapshot(positions.getPositionById(id));
        var entity=positionRepository.findById(id).orElseThrow();
        entity.setUpdatedBy(actor);
        var result=positions.updatePosition(id,request);
        positionRepository.flush();
        audit.recordCatalog("positions","POSITION_UPDATE",actor,id,before,snapshot(result));
        return result;
    }

    /**
     * Chức năng: Ngừng hoạt động chức vụ và ghi nhật ký audit POSITION_DEACTIVATE.
     * Annotation: @Transactional đảm bảo khóa timeline, vô hiệu hóa chức vụ và ghi audit trong một giao dịch.
     * Xử lý & Kết quả: Chụp snapshot trước thay đổi, gán updatedBy, gọi PositionService.deletePosition, flush và ghi audit.
     */
    @Transactional
    public void deactivatePosition(Long id, Long actor) {
        requireActor(actor); guard.lockTimeline();
        var before=snapshot(positions.getPositionById(id));
        var entity=positionRepository.findById(id).orElseThrow();
        entity.setUpdatedBy(actor);
        positions.deletePosition(id);
        positionRepository.flush();
        audit.recordCatalog("positions","POSITION_DEACTIVATE",actor,id,before,snapshot(positions.getPositionById(id)));
    }

    /**
     * Chức năng: Chuyển đổi thông tin phòng ban sang Map phẳng để lưu làm dữ liệu JSON trong audit log.
     */
    private Map<String,String> snapshot(DepartmentDTO d) {
        Map<String,String> data=new LinkedHashMap<>();
        data.put("departmentCode",d.getDepartmentCode()); data.put("departmentName",d.getDepartmentName());
        data.put("description",d.getDescription()); data.put("isActive",String.valueOf(d.getIsActive()));
        return data;
    }

    /**
     * Chức năng: Chuyển đổi thông tin chức vụ sang Map phẳng để lưu làm dữ liệu JSON trong audit log.
     */
    private Map<String,String> snapshot(PositionDTO p) {
        Map<String,String> data=new LinkedHashMap<>();
        data.put("positionCode",p.getPositionCode()); data.put("positionName",p.getPositionName());
        data.put("description",p.getDescription()); data.put("isActive",String.valueOf(p.getIsActive()));
        return data;
    }
}
