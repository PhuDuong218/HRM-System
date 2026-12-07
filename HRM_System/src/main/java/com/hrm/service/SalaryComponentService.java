package com.hrm.service;

import com.hrm.dto.SalaryComponentDTO;
import com.hrm.dto.SalaryComponentRequestDTO;
import com.hrm.model.SalaryComponent;
import com.hrm.repository.SalaryComponentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Service quản lý danh mục các thành phần lương (lương cơ bản, phụ cấp, thưởng, khấu trừ...) trong phân hệ Tiền lương.
 * Đánh dấu @Service để Spring quản lý và thực hiện các thao tác CRUD kèm ràng buộc mã duy nhất và vô hiệu hóa mềm.
 */
@Service
public class SalaryComponentService {

    private final SalaryComponentRepository repository;

    /**
     * Chức năng: Khởi tạo SalaryComponentService với SalaryComponentRepository.
     * Đầu vào: repository - JPA repository thao tác bảng thành phần lương.
     * Xử lý & Kết quả: Gán dependency phục vụ truy vấn và cập nhật danh mục thành phần lương.
     */
    public SalaryComponentService(SalaryComponentRepository repository) {
        this.repository = repository;
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách thành phần lương hiện có trong hệ thống.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Gọi repository.findAll(), chuyển đổi sang SalaryComponentDTO và trả về danh sách.
     */
    // 1. Lấy tất cả danh mục
    public List<SalaryComponentDTO> getAllComponents() {
        return repository.findAll().stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /**
     * Chức năng: Lấy thông tin chi tiết một thành phần lương theo ID.
     * Đầu vào: id - ID thành phần lương.
     * Xử lý & Kết quả: Tìm trong repository; ném RuntimeException nếu không tồn tại, ngược lại trả về SalaryComponentDTO.
     */
    // 2. Lấy chi tiết theo ID
    public SalaryComponentDTO getComponentById(Long id) {
        SalaryComponent entity = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy thành phần lương với ID: " + id));
        return toDTO(entity);
    }

    /**
     * Chức năng: Tạo mới một thành phần lương sau khi chuẩn hóa mã viết hoa và kiểm tra không trùng lặp.
     * Đầu vào / Annotation: @Transactional đảm bảo tính toàn vẹn lưu DB; request (SalaryComponentRequestDTO).
     * Xử lý & Kết quả: Kiểm tra trùng mã qua existsByComponentCode, lưu entity mới qua repository và trả về DTO.
     */
    // 3. Thêm mới khoản lương (kiểm tra UNIQUE mã khoản lương)
    @Transactional
    public SalaryComponentDTO createComponent(SalaryComponentRequestDTO request) {
        String code = request.getComponentCode().trim().toUpperCase();
        // Ngăn tạo trùng mã thành phần lương
        if (repository.existsByComponentCode(code)) {
            throw new RuntimeException("Mã thành phần lương đã tồn tại: " + code);
        }

        SalaryComponent entity = new SalaryComponent();
        entity.setComponentCode(code);
        entity.setComponentName(request.getComponentName().trim());
        entity.setDirection(request.getDirection());
        entity.setIsActive(request.getIsActive() != null ? request.getIsActive() : true);
        entity.setCreatedAt(LocalDateTime.now());

        SalaryComponent saved = repository.save(entity);
        return toDTO(saved);
    }

    /**
     * Chức năng: Cập nhật thông tin một thành phần lương theo ID.
     * Đầu vào / Annotation: @Transactional; id thành phần lương và request (SalaryComponentRequestDTO).
     * Xử lý & Kết quả: Kiểm tra tồn tại và trùng mã nếu đổi code, cập nhật các trường qua repository.save và trả về DTO.
     */
    // 4. Cập nhật thông tin
    @Transactional
    public SalaryComponentDTO updateComponent(Long id, SalaryComponentRequestDTO request) {
        SalaryComponent entity = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy thành phần lương với ID: " + id));

        // Nếu người dùng muốn đổi code, kiểm tra xem code mới có bị trùng với bản ghi khác không
        String newCode = request.getComponentCode().trim().toUpperCase();
        if (!entity.getComponentCode().equalsIgnoreCase(newCode) && repository.existsByComponentCode(newCode)) {
            throw new RuntimeException("Mã thành phần lương mới đã tồn tại: " + newCode);
        }

        entity.setComponentCode(newCode);
        entity.setComponentName(request.getComponentName().trim());
        entity.setDirection(request.getDirection());
        if (request.getIsActive() != null) {
            entity.setIsActive(request.getIsActive());
        }
        entity.setUpdatedAt(LocalDateTime.now());

        SalaryComponent updated = repository.save(entity);
        return toDTO(updated);
    }

    /**
     * Chức năng: Vô hiệu hóa (soft delete) thành phần lương bằng cách đặt isActive = false thay vì xóa cứng bản ghi.
     * Đầu vào / Annotation: @Transactional; id - ID thành phần lương cần ngừng sử dụng.
     * Xử lý & Kết quả: Tìm entity trong repository, cập nhật trạng thái không hoạt động và lưu lại (tránh vi phạm trigger cấm xóa).
     */
    // 5. Vô hiệu hóa (Soft Delete để tránh trigger tr_salary_components_no_delete của SQL Server)
    @Transactional
    public void deactivateComponent(Long id) {
        SalaryComponent entity = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy thành phần lương với ID: " + id));
        
        entity.setIsActive(false);
        entity.setUpdatedAt(LocalDateTime.now());
        repository.save(entity);
    }

    /**
     * Chức năng: Chuyển đổi entity SalaryComponent sang SalaryComponentDTO để trả về tầng trên.
     * Đầu vào: entity - đối tượng SalaryComponent từ cơ sở dữ liệu.
     * Xử lý & Kết quả: Ánh xạ các trường id, mã, tên, chiều cộng/trừ và trạng thái hoạt động sang DTO.
     */
    private SalaryComponentDTO toDTO(SalaryComponent entity) {
        return new SalaryComponentDTO(
                entity.getComponentId(),
                entity.getComponentCode(),
                entity.getComponentName(),
                entity.getDirection(),
                entity.getIsActive()
        );
    }
}