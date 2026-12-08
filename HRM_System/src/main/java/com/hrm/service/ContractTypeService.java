package com.hrm.service;

import java.time.LocalDateTime;
import java.util.List;
import com.hrm.dto.ContractTypeRequest;
import com.hrm.dto.ContractTypeResponse;
import com.hrm.exception.BusinessException;
import com.hrm.model.ContractType;
import com.hrm.repository.ContractTypeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service quản lý danh mục loại hợp đồng lao động (xem danh sách, chi tiết, tạo mới, cập nhật và ngừng kích hoạt).
 * {@code @Service} đánh dấu bean tầng nghiệp vụ; {@code @Transactional(readOnly = true)} mặc định dùng giao dịch chỉ đọc để tối ưu truy vấn.
 */
@Service
@Transactional(readOnly = true)
public class ContractTypeService {
    private final ContractTypeRepository repository;
    private final BusinessAuditService audit;
    private final java.time.Clock clock;

    /**
     * Khởi tạo service với repository loại hợp đồng, dịch vụ ghi nhật ký kiểm toán và đồng hồ hệ thống.
     *
     * @param repository kho lưu trữ dữ liệu loại hợp đồng
     * @param audit dịch vụ ghi lịch sử thay đổi nghiệp vụ
     * @param clock đồng hồ lấy thời gian chuẩn cho hệ thống
     */
    public ContractTypeService(ContractTypeRepository repository, BusinessAuditService audit, java.time.Clock clock) {
        this.repository = repository;
        this.audit=audit; this.clock=clock;
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách loại hợp đồng hiện có trong hệ thống.
     * Xử lý & Kết quả: Truy vấn qua {@code ContractTypeRepository} và ánh xạ sang danh sách {@code ContractTypeResponse}.
     *
     * @return danh sách DTO loại hợp đồng
     */
    public List<ContractTypeResponse> getAll() {
        return repository.findAll().stream().map(this::toResponse).toList();
    }

    /**
     * Chức năng: Lấy thông tin chi tiết của một loại hợp đồng theo ID.
     * Đầu vào: {@code id} mã định danh loại hợp đồng.
     * Xử lý & Kết quả: Tìm bản ghi qua {@code require(id)} và trả về {@code ContractTypeResponse}.
     *
     * @param id mã loại hợp đồng
     * @return thông tin chi tiết loại hợp đồng
     */
    public ContractTypeResponse getOne(Long id) {
        return toResponse(require(id));
    }

    /**
     * Chức năng: Tạo mới một loại hợp đồng lao động và ghi nhận nhật ký kiểm toán.
     * Đầu vào / Annotation: {@code request} dữ liệu loại hợp đồng mới; {@code @Transactional} mở giao dịch ghi dữ liệu.
     * Xử lý & Kết quả: Kiểm tra tính hợp lệ, tránh trùng mã loại, lưu qua {@code ContractTypeRepository} và ghi audit qua {@code BusinessAuditService}.
     *
     * @param request thông tin loại hợp đồng cần tạo
     * @return thông tin loại hợp đồng vừa được lưu
     */
    @Transactional
    public ContractTypeResponse create(ContractTypeRequest request) {
        validate(request);
        // Chặn tạo mới loại CTV_CAN_RA_SOAT vì giá trị này chỉ giữ lại cho dữ liệu hồ sơ cũ
        if(request.termKind()==com.hrm.enums.ContractTermKind.CTV_CAN_RA_SOAT)
            throw new BusinessException(HttpStatus.CONFLICT,"CTV_CAN_RA_SOAT chỉ giữ metadata hồ sơ cũ; cần phân loại nghiệp vụ trước khi tạo mới");
        String code = request.typeCode().trim();
        // Kiểm tra trùng mã loại hợp đồng trước khi lưu vào cơ sở dữ liệu
        if (repository.existsByTypeCode(code)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Mã loại hợp đồng đã tồn tại");
        }
        ContractType entity = new ContractType();
        entity.setTypeCode(code);
        entity.setTermKind(request.termKind());
        entity.setMaxMonths(request.maxMonths());
        entity.setTypeName(request.typeName().trim());
        entity.setIsActive(true);
        entity.setCreatedAt(LocalDateTime.now(clock));
        // Lưu loại hợp đồng mới và ghi nhận nhật ký thay đổi nghiệp vụ
        var result=toResponse(repository.saveAndFlush(entity));
        audit.record("contract_types",result.contractTypeId(),"CONTRACT_TYPE_CREATE",request.reason().trim(),null,result);
        return result;
    }

    /**
     * Chức năng: Cập nhật tên loại hợp đồng và trạng thái hoạt động, đồng thời ghi nhật ký kiểm toán.
     * Đầu vào / Annotation: {@code id} loại hợp đồng và {@code request} dữ liệu cập nhật; {@code @Transactional} cho phép ghi thay đổi.
     * Xử lý & Kết quả: Chặn sửa mã loại và quy tắc kỳ hạn để bảo toàn lịch sử, lưu vào {@code ContractTypeRepository} và ghi audit before/after.
     *
     * @param id mã loại hợp đồng cần cập nhật
     * @param request dữ liệu cập nhật
     * @return thông tin loại hợp đồng sau khi cập nhật
     */
    @Transactional
    public ContractTypeResponse update(Long id, ContractTypeRequest request) {
        ContractType entity = require(id);
        var before=toResponse(entity);
        // Không cho phép thay đổi mã loại hợp đồng sau khi đã phát sinh dữ liệu
        if (!entity.getTypeCode().equals(request.typeCode().trim())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Không đổi mã loại sau khi tạo");
        }
        validate(request);
        // Không cho sửa termKind và maxMonths để giữ nguyên quy tắc cho các hợp đồng lịch sử
        if (entity.getTermKind()!=request.termKind() || !java.util.Objects.equals(entity.getMaxMonths(),request.maxMonths()))
            throw new BusinessException(HttpStatus.CONFLICT,"Không đổi quy tắc loại đã tạo; tạo loại mới để giữ lịch sử");
        entity.setTypeName(request.typeName().trim());
        if (request.isActive() != null) entity.setIsActive(request.isActive());
        entity.setUpdatedAt(LocalDateTime.now(clock));
        var result=toResponse(repository.saveAndFlush(entity));
        audit.record("contract_types",id,"CONTRACT_TYPE_UPDATE",request.reason().trim(),before,result);
        return result;
    }

    /**
     * Chức năng: Ngừng kích hoạt (vô hiệu hóa) một loại hợp đồng theo ID.
     * Đầu vào / Annotation: {@code id} mã loại hợp đồng; {@code @Transactional} mở giao dịch ghi dữ liệu.
     * Xử lý & Kết quả: Tìm bản ghi, đặt {@code isActive = false}, cập nhật thời gian sửa và lưu lại vào {@code ContractTypeRepository}.
     *
     * @param id mã loại hợp đồng cần vô hiệu hóa
     */
    @Transactional
    public void deactivate(Long id) {
        ContractType entity = require(id);
        entity.setIsActive(false);
        entity.setUpdatedAt(LocalDateTime.now());
        repository.saveAndFlush(entity);
    }

    /**
     * Chức năng: Kiểm tra ràng buộc nghiệp vụ cho dữ liệu yêu cầu tạo/sửa loại hợp đồng.
     * Xử lý & Kết quả: Bắt buộc có lý do (tối đa 500 ký tự), có {@code termKind}, và chỉ cho phép {@code maxMonths} (1-36) đối với loại {@code XAC_DINH}.
     *
     * @param r dữ liệu yêu cầu cần kiểm tra
     */
    private void validate(ContractTypeRequest r) {
        if(r.reason()==null || r.reason().isBlank() || r.reason().trim().length()>500) throw new BusinessException(HttpStatus.BAD_REQUEST,"Cần lý do tối đa 500 ký tự");
        if(r.termKind()==null) throw new BusinessException(HttpStatus.BAD_REQUEST,"Bắt buộc termKind");
        // Hợp đồng xác định thời hạn bắt buộc số tháng tối đa từ 1 đến 36; các loại khác không được nhập maxMonths
        if(r.termKind()==com.hrm.enums.ContractTermKind.XAC_DINH) {
            if(r.maxMonths()==null || r.maxMonths()<1 || r.maxMonths()>36) throw new BusinessException(HttpStatus.BAD_REQUEST,"XAC_DINH cần maxMonths từ 1 đến 36");
        } else if(r.maxMonths()!=null) throw new BusinessException(HttpStatus.BAD_REQUEST,"maxMonths chỉ dành cho XAC_DINH");
    }
    /**
     * Chức năng: Tìm kiếm loại hợp đồng theo ID, ném lỗi {@code 404 Not Found} nếu không tồn tại.
     *
     * @param id mã loại hợp đồng
     * @return entity {@code ContractType} tìm được
     */
    private ContractType require(Long id) {
        return repository.findById(id).orElseThrow(() ->
            new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy loại hợp đồng"));
    }

    /**
     * Chức năng: Chuyển đổi entity {@code ContractType} sang DTO {@code ContractTypeResponse}.
     *
     * @param entity thực thể loại hợp đồng
     * @return DTO phản hồi thông tin loại hợp đồng
     */
    private ContractTypeResponse toResponse(ContractType entity) {
        return new ContractTypeResponse(entity.getContractTypeId(), entity.getTypeCode(),
                entity.getTypeName(), entity.getIsActive(), entity.getTermKind(), entity.getMaxMonths());
    }
}
