
package com.hrm.service;

import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hrm.dto.LeaveTypeDTO;
import com.hrm.dto.LeaveTypeRequestDTO;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.model.LeaveType;
import com.hrm.repository.LeaveTypeRepository;
import com.hrm.util.PagingUtils;

/**
 * Service quản lý danh mục loại nghỉ phép: thêm mới, cập nhật, ngừng sử dụng (xóa mềm),
 * phân trang và tìm kiếm theo từ khóa hoặc trạng thái hoạt động.
 * @Service đánh dấu đây là Spring bean tầng dịch vụ nghiệp vụ.
 */
@Service
public class LeaveTypeService {

    private final LeaveTypeRepository leaveTypeRepository;

    /** Khởi tạo service với LeaveTypeRepository để truy xuất bảng loại nghỉ phép. */
    public LeaveTypeService(LeaveTypeRepository leaveTypeRepository) {
        this.leaveTypeRepository = leaveTypeRepository;
    }

    // 1. Lấy danh sách loại nghỉ có phân trang
    /**
     * Lấy danh sách loại nghỉ phép có phân trang, sắp xếp mới nhất theo leaveTypeId.
     * @Transactional(readOnly = true) tối ưu truy vấn chỉ đọc và trả về Page<LeaveTypeDTO>.
     */
    @Transactional(readOnly = true)
    public Page<LeaveTypeDTO> getLeaveTypesPage(int page, int size) {

        return leaveTypeRepository.findAll(
                PagingUtils.create(
                        page,
                        size,
                        Sort.by(
                                Sort.Direction.DESC,
                                "leaveTypeId"
                        )
                )
        ).map(this::toDTO);
    }

    // 2. Lấy loại nghỉ theo ID
    /**
     * Lấy chi tiết một loại nghỉ phép theo ID; trả về LeaveTypeDTO hoặc ném ResourceNotFoundException nếu không tồn tại.
     */
    @Transactional(readOnly = true)
    public LeaveTypeDTO getLeaveTypeById(Long id) {
        return toDTO(findRequired(id));
    }

    // 3. Thêm loại nghỉ
    /**
     * Tạo mới loại nghỉ phép vào danh mục.
     * Đầu vào: LeaveTypeRequestDTO; @Transactional đảm bảo lưu dữ liệu nhất quán.
     * Xử lý & Kết quả: Kiểm tra trùng mã loại nghỉ, gán mặc định kích hoạt nếu trống và trả về DTO đã lưu.
     */
    @Transactional
    public LeaveTypeDTO addLeaveType(LeaveTypeRequestDTO request) {

        String code = request.getTypeCode().trim();

        // Chặn tạo trùng mã loại nghỉ đã có trong hệ thống
        if (leaveTypeRepository.existsByTypeCode(code)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Mã loại nghỉ đã tồn tại: " + code
            );
        }

        LeaveType leaveType = new LeaveType();

        leaveType.setTypeCode(code);
        leaveType.setTypeName(request.getTypeName().trim());
        leaveType.setIsPaid(request.getIsPaid());

        leaveType.setIsActive(
                request.getIsActive() == null
                        ? true
                        : request.getIsActive()
        );

        leaveType.setCreatedAt(LocalDateTime.now(java.time.ZoneOffset.UTC));

        return toDTO(leaveTypeRepository.saveAndFlush(leaveType));
    }

    // 4. Cập nhật loại nghỉ
    /**
     * Cập nhật tên loại nghỉ và trạng thái kích hoạt theo ID.
     * Đầu vào: ID loại nghỉ và LeaveTypeRequestDTO; @Transactional đảm bảo giao dịch cập nhật an toàn.
     * Xử lý & Kết quả: Chặn sửa mã loại nghỉ và chế độ hưởng lương (isPaid), lưu thay đổi và trả về DTO.
     */
    @Transactional
    public LeaveTypeDTO updateLeaveType(
            Long id,
            LeaveTypeRequestDTO request) {

        LeaveType leaveType = findRequired(id);

        String code = request.getTypeCode().trim();

        // Không cho phép đổi mã loại nghỉ sau khi đã phát sinh dữ liệu
        if (!leaveType.getTypeCode().equals(code)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Không được thay đổi mã loại nghỉ"
            );
        }

        // Không cho phép thay đổi tính chất hưởng lương nhằm bảo toàn lịch sử tính lương/phép
        if (!java.util.Objects.equals(
                leaveType.getIsPaid(),
                request.getIsPaid())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Không được thay đổi chế độ hưởng lương của loại nghỉ đã tạo"
            );
        }

        leaveType.setTypeName(request.getTypeName().trim());

        if (request.getIsActive() != null) {
            leaveType.setIsActive(request.getIsActive());
        }

        leaveType.setUpdatedAt(LocalDateTime.now(java.time.ZoneOffset.UTC));

        return toDTO(leaveTypeRepository.saveAndFlush(leaveType));
    }

    // 5. Ngừng sử dụng loại nghỉ (không xóa khỏi database)
    /**
     * Ngừng sử dụng loại nghỉ (xóa mềm bằng cách đặt isActive = false) để giữ nguyên lịch sử đơn cũ.
     */
    @Transactional
    public void deleteLeaveType(Long id) {

        LeaveType leaveType = findRequired(id);

        leaveType.setIsActive(false);
        leaveType.setUpdatedAt(LocalDateTime.now(java.time.ZoneOffset.UTC));

        leaveTypeRepository.saveAndFlush(leaveType);
    }

    // 6. Tìm loại nghỉ theo ID
    /**
     * Tìm thực thể LeaveType theo ID; ném ResourceNotFoundException nếu không tìm thấy.
     */
    private LeaveType findRequired(Long id) {

        return leaveTypeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy loại nghỉ: " + id
                ));
    }

    // 7. Chuyển Entity thành DTO
    /**
     * Ánh xạ entity LeaveType sang LeaveTypeDTO trả về cho client.
     */
    private LeaveTypeDTO toDTO(LeaveType leaveType) {

        return new LeaveTypeDTO(
                leaveType.getLeaveTypeId(),
                leaveType.getTypeCode(),
                leaveType.getTypeName(),
                leaveType.getIsPaid(),
                leaveType.getIsActive()
        );
    }

    /**
     * Tìm kiếm loại nghỉ theo từ khóa (mã/tên loại nghỉ) và trạng thái kích hoạt có phân trang.
     * Nếu không truyền bộ lọc thì tái sử dụng getLeaveTypesPage; @Transactional(readOnly = true) cho truy vấn đọc.
     */
    @Transactional(readOnly = true)
    public Page<LeaveTypeDTO> searchLeaveTypes(String keyword, Boolean active, int page, int size) {
        if ((keyword == null || keyword.isBlank()) && active == null) return getLeaveTypesPage(page, size);
        PagingUtils.create(page, size, Sort.unsorted());
        var rows = leaveTypeRepository.findAll(Sort.by(Sort.Direction.DESC, "leaveTypeId"))
                .stream().filter(row -> active == null || active.equals(row.getIsActive()))
                .filter(row -> com.hrm.util.PersonnelSearch.matches(keyword, row.getTypeCode(), row.getTypeName()))
                .map(this::toDTO).toList();
        return com.hrm.util.PersonnelSearch.page(rows, page, size);
    }
}
