package com.hrm.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import com.hrm.dto.*;
import com.hrm.exception.BusinessException;
import com.hrm.model.AllowanceType;
import com.hrm.repository.AllowanceTypeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service quản lý danh mục loại phụ cấp (AllowanceType) như phụ cấp ăn trưa, xăng xe, thâm niên...
 * Đánh dấu @Service và @Transactional(readOnly=true) mặc định chỉ đọc; các thao tác ghi sẽ mở transaction ghi và lưu audit nghiệp vụ.
 */
@Service
@Transactional(readOnly=true)
public class AllowanceTypeService {
    private final AllowanceTypeRepository types;
    private final BusinessAuditService audit;
    private final Clock clock;
    private PayrollExecutionService payrollExecutionService;
    /**
     * Chức năng: Khởi tạo AllowanceTypeService với repository loại phụ cấp, service ghi audit và đồng hồ hệ thống.
     * Đầu vào: types (AllowanceTypeRepository), audit (BusinessAuditService), clock (Clock).
     * Xử lý & Kết quả: Gán các dependency phục vụ CRUD danh mục phụ cấp.
     */
    public AllowanceTypeService(AllowanceTypeRepository types,BusinessAuditService audit,Clock clock) {
        this.types=types; this.audit=audit; this.clock=clock;
    }
    /**
     * Chức năng: Tiêm tùy chọn PayrollExecutionService theo cơ chế lazy để tránh phụ thuộc vòng giữa các service.
     * Đầu vào: @Autowired(required = false) và @Lazy trên PayrollExecutionService.
     * Xử lý & Kết quả: Lưu tham chiếu PayrollExecutionService phục vụ đồng bộ phụ cấp thâm niên khi liệt kê.
     */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    public void setPayrollExecutionService(PayrollExecutionService payrollExecutionService) {
        this.payrollExecutionService = payrollExecutionService;
    }
    /**
     * Chức năng: Lấy toàn bộ danh sách loại phụ cấp trong hệ thống.
     * Đầu vào: @Transactional mở transaction ghi để đồng bộ phụ cấp thâm niên nếu có.
     * Xử lý & Kết quả: Đồng bộ phụ cấp thâm niên theo ngày hiện tại (nếu PayrollExecutionService khả dụng), truy vấn types.findAll() và ánh xạ sang danh sách AllowanceTypeResponse.
     */
    @Transactional
    public List<AllowanceTypeResponse> list() {
        // Đồng bộ danh mục/mức phụ cấp thâm niên trước khi trả danh sách loại phụ cấp
        if (payrollExecutionService != null) {
            payrollExecutionService.ensureSeniorityAllowancesSynced(java.time.LocalDate.now(clock));
        }
        return types.findAll().stream().map(this::dto).toList();
    }
    /**
     * Chức năng: Lấy chi tiết một loại phụ cấp theo ID.
     * Đầu vào: id (ID loại phụ cấp).
     * Xử lý & Kết quả: Gọi require(id) tìm bản ghi và chuyển đổi sang AllowanceTypeResponse.
     */
    public AllowanceTypeResponse get(Long id) { return dto(require(id)); }

    /**
     * Chức năng: Tạo mới một loại phụ cấp.
     * Đầu vào: @Transactional; r (AllowanceTypeRequest chứa mã, tên, mô tả, cờ thuế/BHXH và lý do).
     * Xử lý & Kết quả: Kiểm tra trùng mã loại qua types.existsByTypeCode, lưu entity qua types.saveAndFlush, ghi BusinessAuditService và trả về AllowanceTypeResponse.
     */
    @Transactional
    public AllowanceTypeResponse create(AllowanceTypeRequest r) {
        // Không cho phép tạo trùng mã loại phụ cấp
        if (types.existsByTypeCode(r.typeCode().trim())) throw conflict("Mã phụ cấp đã tồn tại");
        var t=new AllowanceType();
        t.setTypeCode(r.typeCode().trim()); t.setTypeName(r.typeName().trim());
        t.setDescription(r.description()); t.setIsActive(true); t.setCreatedAt(LocalDateTime.now(clock));
        applyPayrollFlags(t, r);
        types.saveAndFlush(t);
        var after=dto(t);
        audit.record("allowance_types",t.getAllowanceTypeId(),"ALLOWANCE_TYPE_CREATE",r.reason().trim(),null,after);
        return after;
    }
    /**
     * Chức năng: Cập nhật thông tin loại phụ cấp hiện có.
     * Đầu vào: @Transactional; id (ID loại phụ cấp), r (AllowanceTypeRequest chứa thông tin mới và lý do).
     * Xử lý & Kết quả: Khóa bản ghi qua lock(id), chặn sửa mã typeCode, cập nhật trường và cờ tính lương, lưu qua types.saveAndFlush, ghi audit before/after và trả về AllowanceTypeResponse.
     */
    @Transactional
    public AllowanceTypeResponse update(Long id,AllowanceTypeRequest r) {
        var t=lock(id);
        // Mã loại phụ cấp là khóa nghiệp vụ cố định sau khi tạo
        if (!t.getTypeCode().equals(r.typeCode().trim())) throw conflict("Không đổi mã loại sau tạo");
        var before=dto(t);
        t.setTypeName(r.typeName().trim()); t.setDescription(r.description());
        if (r.isActive()!=null) t.setIsActive(r.isActive());
        applyPayrollFlags(t, r);
        t.setUpdatedAt(LocalDateTime.now(clock)); types.saveAndFlush(t);
        var after=dto(t);
        audit.record("allowance_types",id,"ALLOWANCE_TYPE_UPDATE",r.reason().trim(),before,after);
        return after;
    }
    /**
     * Chức năng: Ngừng kích hoạt (xóa mềm) một loại phụ cấp kèm lý do bắt buộc.
     * Đầu vào: @Transactional; id (ID loại phụ cấp), reason (lý do ngừng áp dụng, tối đa 500 ký tự).
     * Xử lý & Kết quả: Kiểm tra lý do hợp lệ, khóa bản ghi qua lock(id), đặt isActive=false, lưu DB và ghi audit ALLOWANCE_TYPE_DEACTIVATE.
     */
    @Transactional
    public void deactivate(Long id,String reason) {
        // Bắt buộc nhập lý do ngừng áp dụng không quá 500 ký tự
        if (reason==null || reason.isBlank() || reason.length()>500) throw conflict("Cần lý do <=500 ký tự");
        var t=lock(id); var before=dto(t);
        t.setIsActive(false); t.setUpdatedAt(LocalDateTime.now(clock)); types.saveAndFlush(t);
        audit.record("allowance_types",id,"ALLOWANCE_TYPE_DEACTIVATE",reason.trim(),before,dto(t));
    }
    /**
     * Chức năng: Tìm loại phụ cấp theo ID để đọc.
     * Đầu vào: id (ID loại phụ cấp).
     * Xử lý & Kết quả: Gọi types.findById(id), ném BusinessException 404 nếu không tồn tại.
     */
    private AllowanceType require(Long id) {
        return types.findById(id).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND,"Không có loại phụ cấp"));
    }
    /**
     * Chức năng: Tìm và khóa bi quan bản ghi loại phụ cấp để phục vụ cập nhật an toàn.
     * Đầu vào: id (ID loại phụ cấp).
     * Xử lý & Kết quả: Gọi types.findByIdForUpdate(id), ném BusinessException 404 nếu không tồn tại.
     */
    private AllowanceType lock(Long id) {
        return types.findByIdForUpdate(id).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND,"Không có loại phụ cấp"));
    }
    /**
     * Chức năng: Chuyển đổi entity AllowanceType sang DTO AllowanceTypeResponse.
     * Đầu vào: t (entity AllowanceType).
     * Xử lý & Kết quả: Tạo và trả về AllowanceTypeResponse đầy đủ các cờ tính thuế và đóng BHXH.
     */
    private AllowanceTypeResponse dto(AllowanceType t) {
        return new AllowanceTypeResponse(t.getAllowanceTypeId(),t.getTypeCode(),t.getTypeName(),t.getDescription(),
                t.getIsActive(),t.isTaxable(),t.isCountsForSocialInsurance());
    }
    /**
     * Chức năng: Áp dụng các cờ tính thuế TNCN và tính đóng BHXH từ request vào entity AllowanceType.
     * Đầu vào: type (entity đích), request (dữ liệu đầu vào).
     * Xử lý & Kết quả: Cập nhật taxable và countsForSocialInsurance nếu request có truyền giá trị.
     */
    private void applyPayrollFlags(AllowanceType type, AllowanceTypeRequest request) {
        if (request.isTaxable() != null) type.setTaxable(request.isTaxable());
        if (request.countsForSocialInsurance() != null)
            type.setCountsForSocialInsurance(request.countsForSocialInsurance());
    }
    /**
     * Chức năng: Tạo nhanh ngoại lệ BusinessException với mã HTTP 409 CONFLICT.
     * Đầu vào: m (thông điệp lỗi nghiệp vụ).
     * Xử lý & Kết quả: Trả về đối tượng BusinessException(HttpStatus.CONFLICT, m).
     */
    private BusinessException conflict(String m) { return new BusinessException(HttpStatus.CONFLICT,m); }
}
