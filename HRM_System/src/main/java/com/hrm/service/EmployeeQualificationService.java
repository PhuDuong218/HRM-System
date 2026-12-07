package com.hrm.service;

import java.time.LocalDateTime;
import java.time.Year;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hrm.dto.EmployeeQualificationDTO;
import com.hrm.dto.EmployeeQualificationRequestDTO;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.model.Employee;
import com.hrm.model.EmployeeQualification;
import com.hrm.model.QualificationLevel;
import com.hrm.repository.EmployeeQualificationRepository;
import com.hrm.repository.EmployeeRepository;
import com.hrm.repository.QualificationLevelRepository;
import com.hrm.util.PagingUtils;

/**
 * Service quản lý bằng cấp và trình độ chuyên môn của nhân viên:
 * tra cứu danh sách/phân trang, thêm mới, cập nhật, xóa mềm, chống trùng lặp và chỉ định trình độ chính.
 * - {@code @Service}: Đánh dấu tầng xử lý nghiệp vụ được Spring quản lý.
 */
@Service
public class EmployeeQualificationService {
    @org.springframework.beans.factory.annotation.Autowired private QualificationMetadata metadata;

    private final EmployeeQualificationRepository repository;
    private final EmployeeRepository employeeRepository;
    private final QualificationLevelRepository levelRepository;

    /**
     * Khởi tạo service với các repository bằng cấp nhân viên, nhân viên và danh mục cấp trình độ.
     */
    public EmployeeQualificationService(EmployeeQualificationRepository repository,
            EmployeeRepository employeeRepository, QualificationLevelRepository levelRepository) {
        this.repository = repository;
        this.employeeRepository = employeeRepository;
        this.levelRepository = levelRepository;
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách bằng cấp (chưa xóa mềm) của một nhân viên.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)} tối ưu cho truy vấn chỉ đọc; nhận {@code employeeId}.
     * Xử lý & Kết quả: Kiểm tra nhân viên tồn tại, truy vấn kèm thông tin cấp trình độ và trả về danh sách {@code EmployeeQualificationDTO}.
     */
    @Transactional(readOnly = true)
    public List<EmployeeQualificationDTO> getEmployeeQualificationsByEmployeeId(Long employeeId) {
        if (!employeeRepository.existsById(employeeId)) {
            throw new ResourceNotFoundException("Khong tim thay nhan vien: " + employeeId);
        }
        return repository.findAllByEmployeeWithLevel(employeeId).stream().map(this::toDTO).toList();
    }

    /**
     * Chức năng: Lấy chi tiết một bản ghi bằng cấp theo ID.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)}; nhận {@code id} bằng cấp.
     * Xử lý & Kết quả: Tìm bằng cấp qua {@code requiredQualification(id)} và chuyển đổi sang {@code EmployeeQualificationDTO}.
     */
    @Transactional(readOnly = true)
    public EmployeeQualificationDTO getEmployeeQualificationById(Long id) {
        return toDTO(requiredQualification(id));
    }

    /**
     * Chức năng: Thêm mới một bằng cấp vào hồ sơ nhân viên.
     * Đầu vào / Annotation: {@code @Transactional} gói thao tác khóa nhân viên, lưu bằng cấp, lưu metadata và cập nhật trình độ chính trong cùng giao dịch;
     * nhận {@code employeeId} và {@code request} ({@code EmployeeQualificationRequestDTO}).
     * Xử lý & Kết quả: Khóa dòng nhân viên, kiểm tra trùng lặp và năm tốt nghiệp, lưu bản ghi mới,
     * tự động đặt làm trình độ chính nếu là bằng đầu tiên hoặc được đánh dấu {@code isPrimary}, trả về {@code EmployeeQualificationDTO}.
     */
    @Transactional
    public EmployeeQualificationDTO addEmployeeQualification(Long employeeId, EmployeeQualificationRequestDTO request) {
        // Khoa dong Employee tranh 2 request dong thoi doi is_primary.
        Employee employee = requiredLockedEmployee(employeeId);
        rejectDuplicate(employeeId,null,request);
        boolean firstQualification = repository.findAllByEmployeeWithLevel(employeeId).isEmpty();
        QualificationLevel level = requiredActiveLevel(request.getQualificationLevelId());
        validateGraduationYear(request.getGraduationYear());
        EmployeeQualification q = new EmployeeQualification();
        q.setEmployee(employee);
        q.setQualificationLevel(level);
        applyDetails(q, request);
        q.setIsPrimary(false);
        q.setCreatedAt(LocalDateTime.now(java.time.ZoneOffset.UTC));
        // Flush ban ghi moi truoc, sau do (neu can) chuyen primary.
        EmployeeQualification saved = repository.saveAndFlush(q);
        if(metadata!=null)metadata.save(saved.getEmployeeQualificationId(),request);
        if (firstQualification || Boolean.TRUE.equals(request.getIsPrimary())) {
            setPrimaryInternal(employeeId, saved);
        }
        return toDTO(saved);
    }

    /**
     * Chức năng: Cập nhật thông tin một bằng cấp hiện có của nhân viên.
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code id} bằng cấp và {@code request}.
     * Xử lý & Kết quả: Khóa nhân viên, kiểm tra trùng lặp (loại trừ bản ghi hiện tại), kiểm tra cấp trình độ còn hiệu lực và năm tốt nghiệp,
     * cập nhật dữ liệu và xử lý chuyển đổi trình độ chính (chặn tự bỏ tích bằng chính hiện tại), trả về {@code EmployeeQualificationDTO}.
     */
    @Transactional
    public EmployeeQualificationDTO updateEmployeeQualification(Long id, EmployeeQualificationRequestDTO request) {
        // Lay id nhan vien truoc, sau do lock dong employee.
        EmployeeQualification q = requiredQualification(id);
        Long employeeId = q.getEmployee().getEmployeeId();
        requiredLockedEmployee(employeeId);

        rejectDuplicate(employeeId,id,request);
        QualificationLevel level = requiredActiveLevel(request.getQualificationLevelId());
        validateGraduationYear(request.getGraduationYear());
        q.setQualificationLevel(level);
        applyDetails(q, request);
        q.setUpdatedAt(LocalDateTime.now(java.time.ZoneOffset.UTC));
        // Nếu bật làm trình độ chính thì chuyển cờ; nếu tắt thì không cho tự bỏ tích trực tiếp bằng chính đang chọn.
        if (Boolean.TRUE.equals(request.getIsPrimary())) {
            setPrimaryInternal(employeeId, q);
        } else if (Boolean.FALSE.equals(request.getIsPrimary())) {
            if(Boolean.TRUE.equals(q.getIsPrimary())) throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Hãy chọn bằng cấp khác làm trình độ chính thay vì bỏ chọn bằng cấp hiện tại.");
            q.setIsPrimary(false);
        }
        repository.saveAndFlush(q);
        if(metadata!=null)metadata.save(q.getEmployeeQualificationId(),request);
        return toDTO(q);
    }

    /**
     * Chức năng: Chỉ định một bằng cấp làm trình độ chính của nhân viên.
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code id} bằng cấp được chọn.
     * Xử lý & Kết quả: Khóa dòng nhân viên, kiểm tra cấp trình độ còn hoạt động ({@code isActive}),
     * gọi {@code setPrimaryInternal} để chuyển đổi an toàn và trả về {@code EmployeeQualificationDTO}.
     */
    @Transactional
    public EmployeeQualificationDTO setPrimaryEmployeeQualification(Long id) {
        EmployeeQualification q = requiredQualification(id);
        Long employeeId = q.getEmployee().getEmployeeId();
        requiredLockedEmployee(employeeId);
        // Không cho phép đặt cấp trình độ đã ngừng sử dụng làm trình độ chính.
        if (!Boolean.TRUE.equals(q.getQualificationLevel().getIsActive())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Khong the chon trinh do da vo hieu hoa lam trinh do chinh");
        }
        setPrimaryInternal(employeeId, q);
        return toDTO(q);
    }

    /**
     * Chức năng: Xóa mềm một bằng cấp khỏi hồ sơ nhân viên.
     * Đầu vào / Annotation: {@code @Transactional}; nhận {@code id} bằng cấp cần xóa.
     * Xử lý & Kết quả: Khóa dòng nhân viên, chặn xóa nếu đây là trình độ chính trong khi nhân viên còn bằng cấp khác,
     * đánh dấu {@code isDeleted = true}, gỡ {@code isPrimary} để giải phóng unique index và lưu DB.
     */
    @Transactional
    public void deleteEmployeeQualification(Long id) {
        // requiredQualification() chi lay ban ghi chua xoa mem.
        EmployeeQualification qualification = requiredQualification(id);
        Long employeeId = qualification.getEmployee().getEmployeeId();

        // Dong bo thao tac xoa voi cac thao tac chuyen trinh do chinh.
        requiredLockedEmployee(employeeId);

        // Bắt buộc chuyển trình độ chính sang bằng cấp khác trước khi xóa bằng chính hiện tại (nếu vẫn còn bằng khác).
        if (Boolean.TRUE.equals(qualification.getIsPrimary()) && repository.findAllByEmployeeWithLevel(employeeId).stream()
                .anyMatch(other -> !other.getEmployeeQualificationId().equals(id))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Hãy chọn bằng cấp khác làm trình độ chính trước khi gỡ bằng cấp này.");
        }

        qualification.setIsDeleted(true);
        qualification.setDeletedAt(LocalDateTime.now(java.time.ZoneOffset.UTC));
        // Chua co thong tin tai khoan dang nhap: deletedBy giu NULL.
        // Giai phong filtered unique index UX_qualifications_primary.
        qualification.setIsPrimary(false);
        qualification.setUpdatedAt(LocalDateTime.now(java.time.ZoneOffset.UTC));
        repository.saveAndFlush(qualification);
    }


    /**
     * Chức năng: Chuyển cờ {@code isPrimary} sang bằng cấp mới mà không vi phạm ràng buộc unique index của SQL Server.
     * Đầu vào: {@code employeeId} và entity {@code selected} sẽ trở thành trình độ chính.
     * Xử lý & Kết quả: Tìm và hạ bằng chính cũ xuống DB ({@code saveAndFlush}) trước khi bật {@code isPrimary = true} cho bằng mới.
     */
    // SQL Server co filtered unique index UX_qualifications_primary (employee_id, WHERE is_primary=1).
    // Ha primary cu + flush truoc khi bat primary moi, tranh vi pham UNIQUE trong cung transaction.
    private void setPrimaryInternal(Long employeeId, EmployeeQualification selected) {
        repository.findPrimaryByEmployeeId(employeeId).ifPresent(old -> {
            if (!old.getEmployeeQualificationId().equals(selected.getEmployeeQualificationId())) {
                old.setIsPrimary(false);
                old.setUpdatedAt(LocalDateTime.now(java.time.ZoneOffset.UTC));
                repository.saveAndFlush(old);
            }
        });
        selected.setIsPrimary(true);
        selected.setUpdatedAt(LocalDateTime.now(java.time.ZoneOffset.UTC));
        repository.saveAndFlush(selected);
    }

 

    /**
     * Chức năng: Gán thông tin chuyên ngành, cơ sở đào tạo, năm tốt nghiệp và số hiệu bằng từ request vào entity.
     */
    private void applyDetails(EmployeeQualification q, EmployeeQualificationRequestDTO r) {
        q.setMajor(blankToNull(r.getMajor()));
        q.setInstitution(blankToNull(r.getInstitution()));
        q.setGraduationYear(r.getGraduationYear());
        q.setCertificateNumber(blankToNull(r.getCertificateNumber()));
    }

    /**
     * Chức năng: Chuẩn hóa chuỗi đầu vào: trả về {@code null} nếu rỗng/chỉ có khoảng trắng, ngược lại cắt khoảng trắng hai đầu.
     */
    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /**
     * Chức năng: Chuẩn hóa chuỗi theo chuẩn Unicode NFC và chữ thường để so sánh phát hiện trùng lặp chính xác.
     */
    private static String normalized(String value) {
        return value==null?"":java.text.Normalizer.normalize(value.strip(),java.text.Normalizer.Form.NFC).toLowerCase(java.util.Locale.ROOT);
    }
    /**
     * Chức năng: Kiểm tra trùng lặp bằng cấp trong hồ sơ của cùng nhân viên (cùng cấp độ, chuyên ngành, trường, năm tốt nghiệp, số hiệu).
     * Đầu vào: {@code employeeId}, {@code excludedId} (ID bỏ qua khi cập nhật) và {@code request}.
     * Xử lý & Kết quả: Ném lỗi {@code CONFLICT} nếu phát hiện bản ghi trùng khớp.
     */
    private void rejectDuplicate(Long employeeId,Long excludedId,EmployeeQualificationRequestDTO request) {
        boolean duplicate=repository.findAllByEmployeeWithLevel(employeeId).stream().anyMatch(q->
            (excludedId==null||!excludedId.equals(q.getEmployeeQualificationId()))
            &&java.util.Objects.equals(q.getQualificationLevel().getQualificationLevelId(),request.getQualificationLevelId())
            &&normalized(q.getMajor()).equals(normalized(request.getMajor()))
            &&normalized(q.getInstitution()).equals(normalized(request.getInstitution()))
            &&java.util.Objects.equals(q.getGraduationYear(),request.getGraduationYear())
            &&normalized(q.getCertificateNumber()).equals(normalized(request.getCertificateNumber())));
        if(duplicate)throw new ResponseStatusException(HttpStatus.CONFLICT,"Bằng cấp này đã tồn tại trong hồ sơ");
    }

    /**
     * Chức năng: Kiểm tra năm tốt nghiệp không được lớn hơn năm hiện tại theo múi giờ Việt Nam ({@code Asia/Ho_Chi_Minh}).
     */
    private void validateGraduationYear(Integer year) {
        if (year != null && year > Year.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).getValue()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Nam tot nghiep khong duoc lon hon nam hien tai");
        }
    }

    /**
     * Chức năng: Lấy cấp trình độ theo ID và xác minh cấp trình độ đang được kích hoạt ({@code isActive = true}).
     */
    private QualificationLevel requiredActiveLevel(Long levelId) {
        QualificationLevel level = levelRepository.findById(levelId).orElseThrow(()
                -> new ResourceNotFoundException("Khong tim thay cap trinh do: " + levelId));
        if (!Boolean.TRUE.equals(level.getIsActive())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cap trinh do da vo hieu hoa");
        }
        return level;
    }

    /**
     * Chức năng: Khóa dòng bản ghi nhân viên ({@code findByIdForUpdate}) để đồng bộ các thao tác thay đổi bằng cấp của cùng một nhân viên.
     */
    private Employee requiredLockedEmployee(Long employeeId) {
        return employeeRepository.findByIdForUpdate(employeeId).orElseThrow(()
                -> new ResourceNotFoundException("Khong tim thay nhan vien: " + employeeId));
    }

    /**
     * Chức năng: Tìm bằng cấp chưa bị xóa mềm theo ID kèm thông tin cấp trình độ; ném {@code ResourceNotFoundException} nếu không thấy.
     */
    private EmployeeQualification requiredQualification(Long id) {
        return repository.findByIdWithLevel(id).orElseThrow(()
                -> new ResourceNotFoundException("Khong tim thay trinh do cua nhan vien: " + id));
    }

    /**
     * Chức năng: Lấy danh sách toàn bộ bằng cấp đang hiển thị kèm thông tin chi tiết để phục vụ tra cứu/tìm kiếm.
     * Đầu vào / Annotation: {@code @Transactional(readOnly=true)}.
     * Xử lý & Kết quả: Trả về danh sách {@code EmployeeQualificationDTO}.
     */
    @Transactional(readOnly=true)
    public List<EmployeeQualificationDTO> searchRows() {
        return repository.findAllVisibleWithDetails().stream().map(this::toDTO).toList();
    }
    /**
     * Chức năng: Chuyển đổi entity {@code EmployeeQualification} sang {@code EmployeeQualificationDTO} và làm giàu thêm metadata (nếu có).
     */
    private EmployeeQualificationDTO toDTO(EmployeeQualification q) {
        QualificationLevel level = q.getQualificationLevel();
        var result = new EmployeeQualificationDTO(
                q.getEmployeeQualificationId(), q.getEmployee().getEmployeeId(),
                level.getQualificationLevelId(), level.getLevelCode(), level.getLevelName(),
                q.getMajor(), q.getInstitution(), q.getGraduationYear(),
                q.getCertificateNumber(), q.getIsPrimary());
        return metadata==null?result:metadata.enrich(result);
    }

    /**
     * Chức năng: Lấy danh sách bằng cấp của một nhân viên có phân trang, ưu tiên đưa trình độ chính lên đầu.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)}; nhận {@code employeeId}, {@code page} và {@code size}.
     * Xử lý & Kết quả: Kiểm tra nhân viên tồn tại, truy vấn phân trang qua {@code findPagedByEmployeeId}
     * sắp xếp giảm dần theo {@code isPrimary} và {@code employeeQualificationId}, trả về {@code Page<EmployeeQualificationDTO>}.
     */
    @Transactional(readOnly = true)
public Page<EmployeeQualificationDTO> getQualificationsPage(
        Long employeeId,
        int page,
        int size) {

    if (!employeeRepository.existsById(employeeId)) {
        throw new ResourceNotFoundException(
                "Không tìm thấy nhân viên: " + employeeId
        );
    }

    return repository.findPagedByEmployeeId(
            employeeId,
            PagingUtils.create(
                    page,
                    size,
                    Sort.by(
                            Sort.Order.desc("isPrimary"),
                            Sort.Order.desc("employeeQualificationId")
                    )
            )
    ).map(this::toDTO);
}
}
