package com.hrm.service;

import java.time.LocalDateTime;
import java.util.List;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import com.hrm.dto.QualificationLevelDTO;
import com.hrm.dto.QualificationLevelRequestDTO;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.model.QualificationLevel;
import com.hrm.repository.QualificationLevelRepository;
import com.hrm.util.PagingUtils;

/**
 * Service xử lý nghiệp vụ danh mục cấp trình độ chuyên môn / bằng cấp trong hệ thống HRM:
 * quản lý thêm, sửa, vô hiệu hóa mềm, tra cứu và tìm kiếm phân trang cấp trình độ.
 * {@code @Service}: đánh dấu bean tầng nghiệp vụ do Spring quản lý.
 */
@Service
public class QualificationLevelService {
    // Thành phần tùy chọn quản lý thứ hạng (rankOrder) của từng cấp trình độ
    @org.springframework.beans.factory.annotation.Autowired private QualificationMetadata metadata;
    private final QualificationLevelRepository repository;

    /**
     * Chức năng: Khởi tạo {@code QualificationLevelService} với repository tương ứng.
     * Đầu vào: {@code repository} (truy cập bảng cấp trình độ).
     * Xử lý & Kết quả: Gán {@code QualificationLevelRepository} cho service.
     */
    public QualificationLevelService(QualificationLevelRepository repository) {
        this.repository = repository;
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách cấp trình độ chuyên môn.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)} tối ưu giao dịch chỉ đọc.
     * Xử lý & Kết quả: Gọi {@code repository.findAll()} và ánh xạ sang {@code List<QualificationLevelDTO>}.
     */
    @Transactional(readOnly = true)
    public List<QualificationLevelDTO> getAllQualificationLevels() {
        return repository.findAll().stream().map(this::toDTO).toList();
    }

    /**
     * Chức năng: Lấy thông tin chi tiết một cấp trình độ theo ID.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)}; nhận {@code id}.
     * Xử lý & Kết quả: Gọi {@code getRequired(id)} và chuyển sang {@code QualificationLevelDTO}.
     */
    @Transactional(readOnly = true)
    public QualificationLevelDTO getQualificationLevelById(Long id) {
        return toDTO(getRequired(id));
    }

    /**
     * Chức năng: Thêm mới một cấp trình độ chuyên môn và lưu thứ hạng nếu có.
     * Đầu vào / Annotation: {@code @Transactional} đảm bảo toàn vẹn dữ liệu; nhận {@code request}.
     * Xử lý & Kết quả: Kiểm tra trùng mã trình độ, lưu qua {@code repository.saveAndFlush(level)}, cập nhật {@code metadata.rank(...)} và trả về {@code QualificationLevelDTO}.
     */
    @Transactional
    public QualificationLevelDTO addQualificationLevel(QualificationLevelRequestDTO request) {
        String code = request.getLevelCode().trim();
        // Chặn tạo mới nếu mã trình độ đã tồn tại trong danh mục
        if (repository.existsByLevelCode(code)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ma trinh do da ton tai: " + code);
        }
        QualificationLevel level = new QualificationLevel();
        level.setLevelCode(code);
        level.setLevelName(request.getLevelName().trim());
        level.setDescription(request.getDescription());
        level.setIsActive(true);
        level.setCreatedAt(LocalDateTime.now(java.time.ZoneOffset.UTC));
        repository.saveAndFlush(level);
        if(metadata!=null)metadata.rank(level.getQualificationLevelId(),request.getRankOrder());
        return toDTO(level);
    }

    /**
     * Chức năng: Cập nhật thông tin cấp trình độ (tên, mô tả, trạng thái hoạt động, thứ hạng).
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code id} và {@code request}.
     * Xử lý & Kết quả: Không cho phép đổi {@code levelCode}, lưu qua {@code repository.saveAndFlush(level)}, cập nhật {@code metadata.rank(...)} và trả về {@code QualificationLevelDTO}.
     */
    @Transactional
    public QualificationLevelDTO updateQualificationLevel(Long id, QualificationLevelRequestDTO request) {
        QualificationLevel level = getRequired(id);
        // Ràng buộc nghiệp vụ: mã trình độ là bất biến sau khi đã tạo
        if (!level.getLevelCode().equals(request.getLevelCode().trim())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Khong duoc thay doi ma trinh do sau khi tao");
        }
        level.setLevelName(request.getLevelName().trim());
        level.setDescription(request.getDescription());
        if (request.getIsActive() != null) level.setIsActive(request.getIsActive());
        level.setUpdatedAt(LocalDateTime.now(java.time.ZoneOffset.UTC));
        repository.saveAndFlush(level);
        if(metadata!=null)metadata.rank(level.getQualificationLevelId(),request.getRankOrder());
        return toDTO(level);
    }

    /**
     * Chức năng: Xóa mềm cấp trình độ bằng cách đặt trạng thái {@code isActive = false}.
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code id}.
     * Xử lý & Kết quả: Tìm bản ghi qua {@code getRequired(id)}, cập nhật trạng thái ngừng dùng và lưu qua {@code repository.saveAndFlush(level)}.
     */
    @Transactional
    public void deleteQualificationLevel(Long id) {
        QualificationLevel level = getRequired(id);
        level.setIsActive(false);
        level.setUpdatedAt(LocalDateTime.now(java.time.ZoneOffset.UTC));
        repository.saveAndFlush(level);
    }

    /**
     * Chức năng: Tìm cấp trình độ theo ID hoặc ném {@code ResourceNotFoundException} nếu không tồn tại.
     * Đầu vào: {@code id} (ID cấp trình độ).
     * Xử lý & Kết quả: Gọi {@code repository.findById(id)} và trả về entity {@code QualificationLevel}.
     */
    private QualificationLevel getRequired(Long id) {
        return repository.findById(id).orElseThrow(() ->
                new ResourceNotFoundException("Khong tim thay cap trinh do: " + id));
    }

    /**
     * Chức năng: Chuyển đổi entity {@code QualificationLevel} sang {@code QualificationLevelDTO} kèm thứ hạng từ {@code metadata}.
     * Đầu vào: {@code level} (entity cấp trình độ).
     * Xử lý & Kết quả: Trả về {@code QualificationLevelDTO}.
     */
    private QualificationLevelDTO toDTO(QualificationLevel level) {
        return new QualificationLevelDTO(level.getQualificationLevelId(), level.getLevelCode(),
                level.getLevelName(), level.getDescription(), level.getIsActive(),metadata==null?null:metadata.rank(level.getQualificationLevelId()));
    }

    /**
     * Chức năng: Lấy danh sách cấp trình độ có phân trang, sắp xếp mới nhất trước theo ID giảm dần.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)}; nhận {@code page} và {@code size}.
     * Xử lý & Kết quả: Truy vấn {@code repository.findAll(...)} với {@code PagingUtils.create(...)} và trả về {@code Page<QualificationLevelDTO>}.
     */
    @Transactional(readOnly = true)
    public Page<QualificationLevelDTO> getLevelsPage(
        int page, int size) {

    return repository.findAll(
            PagingUtils.create(
                    page,
                    size,
                    Sort.by(
                            Sort.Direction.DESC,
                            "qualificationLevelId"
                    )
            )
    ).map(this::toDTO);
}

    /**
     * Chức năng: Tìm kiếm và lọc cấp trình độ theo từ khóa (mã/tên) và trạng thái hoạt động có phân trang.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)}; nhận {@code keyword}, {@code active}, {@code page}, {@code size}.
     * Xử lý & Kết quả: Dùng lại {@code getLevelsPage} nếu không có điều kiện lọc; ngược lại lọc qua {@code PersonnelSearch.matches(...)} và phân trang bằng {@code PersonnelSearch.page(...)}.
     */
    @Transactional(readOnly = true)
    public Page<QualificationLevelDTO> searchLevels(String keyword, Boolean active, int page, int size) {
        // Khi không có từ khóa và không lọc trạng thái thì phân trang trực tiếp từ DB
        if ((keyword == null || keyword.isBlank()) && active == null) return getLevelsPage(page, size);
        PagingUtils.create(page, size, Sort.unsorted());
        // Lọc dữ liệu theo trạng thái hoạt động và khớp từ khóa trên mã/tên trình độ
        var rows = repository.findAll(Sort.by(Sort.Direction.DESC, "qualificationLevelId"))
                .stream().filter(row -> active == null || active.equals(row.getIsActive()))
                .filter(row -> com.hrm.util.PersonnelSearch.matches(keyword, row.getLevelCode(), row.getLevelName()))
                .map(this::toDTO).toList();
        return com.hrm.util.PersonnelSearch.page(rows, page, size);
    }
}
