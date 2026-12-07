package com.hrm.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import com.hrm.dto.*;
import com.hrm.model.*;
import com.hrm.repository.*;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.util.PagingUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service xử lý nghiệp vụ CRUD, tìm kiếm và phân trang danh mục phòng ban.
 * Đánh dấu @Service và @Transactional(readOnly=true) cho các thao tác đọc; hỗ trợ giới hạn phạm vi dữ liệu theo phân quyền HR (PersonnelScopeService) và gắn thông tin Trưởng phòng đương nhiệm vào DTO.
 */
@Service
@Transactional(readOnly=true)
public class DepartmentService {
    @org.springframework.beans.factory.annotation.Autowired private PersonnelScopeService personnelScope;

    private final DepartmentRepository departments;
    private final EmployeeAssignmentRepository assignments;
    private final AssignmentGuardService guard;
    private final Clock clock;

    /** Khởi tạo service với DepartmentRepository, EmployeeAssignmentRepository, AssignmentGuardService và Clock (@Qualifier hrmBusinessClock). */
    public DepartmentService(DepartmentRepository departments, EmployeeAssignmentRepository assignments,
            AssignmentGuardService guard, @Qualifier("hrmBusinessClock") Clock clock) {
        this.departments=departments; this.assignments=assignments; this.guard=guard; this.clock=clock;
    }

    /**
     * Chức năng: Lấy thông tin chi tiết một phòng ban theo ID, bao gồm cả Trưởng phòng hiện tại (nếu có).
     * Đầu vào: id (ID phòng ban).
     * Xử lý & Kết quả: Gọi required() kiểm tra tồn tại và enrich() để bổ sung dữ liệu Trưởng phòng; trả về DepartmentDTO.
     */
    public DepartmentDTO getDepartment(Long id) { return enrich(List.of(required(id))).get(0); }
    /**
     * Chức năng: Lấy toàn bộ danh sách phòng ban thuộc phạm vi người dùng được phép xem.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Nếu là HR thì lọc theo danh sách phòng ban được phân công trong PersonnelScopeService, sau đó làm giàu dữ liệu qua enrich() và trả về List<DepartmentDTO>.
     */
    public List<DepartmentDTO> getAllDepartment() {
        var allowed = PersonnelScopeService.isHr() ? personnelScope.departments() : null;
        return enrich(departments.findAll().stream().filter(d -> allowed == null || allowed.contains(d.getDepartmentId())).toList());
    }

    /**
     * Chức năng: Lấy danh sách phòng ban có phân trang (không kèm điều kiện lọc).
     * Đầu vào: page (chỉ số trang), size (số phần tử mỗi trang).
     * Xử lý & Kết quả: Ủy quyền cho searchDepartments(null, null, page, size) và trả về Page<DepartmentDTO>.
     */
    public Page<DepartmentDTO> getDepartmentsPage(int page,int size) {
        return searchDepartments(null, null, page, size);
    }

    /**
     * Chức năng: Tìm kiếm và phân trang phòng ban theo từ khóa (mã/tên) và trạng thái hoạt động.
     * Đầu vào: keyword (từ khóa tìm kiếm), active (trạng thái hoạt động hoặc null), page, size.
     * Xử lý & Kết quả: Chuẩn hóa chuỗi tìm kiếm, gọi departments.searchScoped() nếu là HR hoặc departments.search() nếu là ADMIN, sau đó enrich() từng trang kết quả.
     */
    public Page<DepartmentDTO> searchDepartments(String keyword, Boolean active, int page, int size) {
        String pattern = keyword == null || keyword.isBlank() ? null : "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
        var paging=PagingUtils.create(page,size,Sort.by(Sort.Direction.DESC,"departmentId"));
        var result=PersonnelScopeService.isHr()?departments.searchScoped(pattern,active,personnelScope.departments(),paging):departments.search(pattern,active,paging);
        return new PageImpl<>(enrich(result.getContent()),result.getPageable(),result.getTotalElements());
    }

    /**
     * Chức năng: Tạo mới một phòng ban trong hệ thống.
     * Đầu vào: @Transactional (mở giao dịch ghi), request (mã phòng ban, tên, mô tả).
     * Xử lý & Kết quả: Kiểm tra trùng mã phòng ban (409 Conflict), lưu entity Department ở trạng thái hoạt động và trả về DepartmentDTO.
     */
    @Transactional
    public DepartmentDTO addDepartment(DepartmentRequestDTO request) {
        // Đảm bảo mã phòng ban là duy nhất trước khi lưu
        if (departments.existsByDepartmentCode(request.getDepartmentCode().trim()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã phòng ban đã tồn tại");
        Department d=new Department();
        d.setDepartmentCode(request.getDepartmentCode().trim());
        d.setDepartmentName(request.getDepartmentName().trim());
        d.setDescription(request.getDescription());
        d.setIsActive(true);
        d.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        return enrich(List.of(departments.saveAndFlush(d))).get(0);
    }

    /**
     * Chức năng: Cập nhật thông tin phòng ban (tên, mô tả, trạng thái hoạt động); không cho phép đổi mã phòng ban.
     * Đầu vào: @Transactional (giao dịch ghi), id (ID phòng ban), request (dữ liệu cập nhật).
     * Xử lý & Kết quả: Khóa timeline qua AssignmentGuardService; nếu ngừng hoạt động (isActive=false) thì kiểm tra không còn Trưởng phòng mở và không còn nhân viên đang công tác; trả về DepartmentDTO.
     */
    @Transactional
    public DepartmentDTO updateDepartment(Long id,DepartmentRequestDTO request) {
        guard.lockTimeline();
        Department d=required(id);
        // Mã phòng ban là định danh cố định, không cho phép thay đổi khi cập nhật
        if(!d.getDepartmentCode().equals(request.getDepartmentCode().trim()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Không được đổi mã phòng ban");
        // Khi đóng/ngừng hoạt động phòng ban, phải đảm bảo không còn trưởng phòng hay nhân sự đang trực thuộc
        if(Boolean.FALSE.equals(request.getIsActive())) {
            guard.requireNoOpenHead(id);
            guard.requireNoDepartmentAssignments(id, LocalDate.now(clock));
        }
        d.setDepartmentName(request.getDepartmentName().trim());
        d.setDescription(request.getDescription());
        if(request.getIsActive()!=null) d.setIsActive(request.getIsActive());
        d.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
        return enrich(List.of(departments.saveAndFlush(d))).get(0);
    }

    /**
     * Chức năng: Xóa mềm (ngừng hoạt động) phòng ban theo ID.
     * Đầu vào: @Transactional (giao dịch ghi), id (ID phòng ban).
     * Xử lý & Kết quả: Khóa timeline, kiểm tra phòng ban không còn Trưởng phòng mở và phân công hiệu lực qua AssignmentGuardService, rồi đặt isActive=false.
     */
    @Transactional
    public void deleteDepartment(Long id) {
        guard.lockTimeline();
        Department d=required(id);
        guard.requireNoOpenHead(id);
        guard.requireNoDepartmentAssignments(id, LocalDate.now(clock));
        d.setIsActive(false);
        d.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
        departments.saveAndFlush(d);
    }

    /**
     * Chức năng: Tìm phòng ban theo ID hoặc ném ngoại lệ nếu không tồn tại.
     * Đầu vào: id (ID phòng ban).
     * Xử lý & Kết quả: Truy vấn DepartmentRepository; ném ResourceNotFoundException (404) nếu không tìm thấy.
     */
    private Department required(Long id) {
        return departments.findById(id).orElseThrow(()->new ResourceNotFoundException("Không tìm thấy phòng ban: "+id));
    }

    /**
     * Chức năng: Bổ sung thông tin Trưởng phòng đương nhiệm vào danh sách DepartmentDTO.
     * Đầu vào: rows (danh sách entity Department).
     * Xử lý & Kết quả: Truy vấn hàng loạt phân công TRUONG_PHONG tại ngày hiện tại (findHeadsAt), phát hiện lỗi trùng hiệu lực (409) và ánh xạ sang List<DepartmentDTO>.
     */
    private List<DepartmentDTO> enrich(List<Department> rows) {
        if(rows.isEmpty()) return List.of();
        Map<Long,EmployeeAssignment> heads=new HashMap<>();
        for(var a:assignments.findHeadsAt(rows.stream().map(Department::getDepartmentId).toList(),LocalDate.now(clock))) {
            // Phát hiện dữ liệu lỗi nếu một phòng ban có nhiều hơn 1 trưởng phòng tại cùng thời điểm
            if(heads.put(a.getDepartment().getDepartmentId(),a)!=null)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Dữ liệu trưởng phòng chồng hiệu lực");
        }
        return rows.stream().map(d->{
            DepartmentDTO dto=new DepartmentDTO();
            dto.setDepartmentId(d.getDepartmentId()); dto.setDepartmentCode(d.getDepartmentCode());
            dto.setDepartmentName(d.getDepartmentName()); dto.setDescription(d.getDescription()); dto.setIsActive(d.getIsActive());
            var a=heads.get(d.getDepartmentId());
            if(a!=null) {
                dto.setHeadEmployeeId(a.getEmployee().getEmployeeId());
                dto.setHeadEmployeeCode(a.getEmployee().getEmployeeCode());
                dto.setHeadFullName(a.getEmployee().getFullName()); dto.setHeadEffectiveFrom(a.getEffectiveFrom());
            }
            return dto;
        }).toList();
    }
}
