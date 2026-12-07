package com.hrm.service;

import java.time.LocalDateTime;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hrm.dto.PositionDTO;
import com.hrm.dto.PositionRequestDTO;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.model.Position;
import com.hrm.repository.PositionRepository;
import com.hrm.util.PagingUtils;

/**
 * Service xử lý nghiệp vụ quản lý Chức vụ (Position) trong hệ thống HRM.
 * Cung cấp các thao tác tra cứu, tìm kiếm phân trang, thêm mới, cập nhật và xóa mềm chức vụ,
 * đồng thời đảm bảo ràng buộc toàn vẹn với dữ liệu phân công nhân sự.
 * {@code @Service}: đánh dấu bean tầng dịch vụ được Spring quản lý.
 */
@Service
public class PositionService {

    private final PositionRepository positionRepository;
    private final AssignmentGuardService guard;
    private final Clock clock;

    /**
     * Khởi tạo PositionService thông qua Constructor Injection.
     * Đầu vào: {@code positionRepository} truy cập bảng chức vụ, {@code guard} kiểm tra ràng buộc phân công,
     * và {@code clock} gắn {@code @Qualifier("hrmBusinessClock")} để lấy thời gian nghiệp vụ chuẩn của hệ thống.
     */
    public PositionService(PositionRepository positionRepository, AssignmentGuardService guard,
            @org.springframework.beans.factory.annotation.Qualifier("hrmBusinessClock") Clock clock) {
        this.positionRepository = positionRepository;
        this.guard=guard;
        this.clock=clock;
    }

    /**
     * Chức năng: Chuyển đổi thực thể {@link Position} sang {@link PositionDTO} để trả về cho tầng Controller.
     * Đầu vào: {@code position} là entity chức vụ từ cơ sở dữ liệu.
     * Kết quả: Đối tượng {@code PositionDTO} chỉ chứa thông tin hiển thị, ẩn các trường audit và phiên bản.
     */
    // Chuyen Entity sang DTO: khong tra cac truong audit / rowVersion.
    private PositionDTO convertToDTO(Position position) {
        PositionDTO dto = new PositionDTO();
        dto.setPositionId(position.getPositionId());
        dto.setPositionCode(position.getPositionCode());
        dto.setPositionName(position.getPositionName());
        dto.setDescription(position.getDescription());
        dto.setIsActive(position.getIsActive());
        return dto;
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách chức vụ trong hệ thống (không phân trang).
     * Annotation: {@code @Transactional(readOnly = true)} tối ưu giao dịch chỉ đọc.
     * Xử lý & Kết quả: Gọi {@code positionRepository.findAll()}, ánh xạ qua {@code convertToDTO} và trả về {@code List<PositionDTO>}.
     */
    @Transactional(readOnly = true)
    public List<PositionDTO> getAllPositions() {
        return positionRepository.findAll().stream()
                .map(this::convertToDTO)
                .toList();
    }

    /**
     * Chức năng: Tra cứu thông tin chi tiết một chức vụ theo ID.
     * Đầu vào & Annotation: {@code id} chức vụ; {@code @Transactional(readOnly = true)} chỉ đọc dữ liệu.
     * Xử lý & Kết quả: Gọi {@code positionRepository.findById(id)}, ném {@code ResourceNotFoundException} nếu không tồn tại, ngược lại trả về {@code PositionDTO}.
     */
    @Transactional(readOnly = true)
    public PositionDTO getPositionById(Long id) {
        Position position = positionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Khong tim thay chuc vu co ID: " + id));
        return convertToDTO(position);
    }

    /**
     * Chức năng: Thêm mới một chức vụ vào danh mục hệ thống.
     * Đầu vào & Annotation: {@code requestDTO} chứa mã, tên và mô tả chức vụ; {@code @Transactional} đảm bảo tính nguyên tử khi ghi DB.
     * Xử lý & Kết quả: Kiểm tra trùng mã chức vụ, mặc định kích hoạt ({@code isActive = true}), gán thời gian tạo UTC, lưu qua {@code positionRepository.save} và trả về {@code PositionDTO}.
     */
    @Transactional
    public PositionDTO addPosition(PositionRequestDTO requestDTO) {
        String code = requestDTO.getPositionCode().trim();

        // Kiểm tra trùng mã chức vụ để đảm bảo mã chức vụ là duy nhất
        if (positionRepository.existsByPositionCode(code)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ma chuc vu da ton tai: " + code);
        }

        Position position = new Position();
        position.setPositionCode(code);
        position.setPositionName(requestDTO.getPositionName().trim());
        position.setDescription(requestDTO.getDescription());
        position.setIsActive(true); // He thong tu gan trang thai khi tao moi
        position.setCreatedAt(LocalDateTime.now(clock.withZone(ZoneOffset.UTC)));

        return convertToDTO(positionRepository.save(position));
    }

    /**
     * Chức năng: Cập nhật tên, mô tả hoặc trạng thái hoạt động của chức vụ hiện có.
     * Đầu vào & Annotation: {@code id} chức vụ cần sửa, {@code requestDTO} dữ liệu mới; {@code @Transactional} quản lý giao dịch ghi.
     * Xử lý & Kết quả: Khóa timeline qua {@code guard}, không cho đổi mã chức vụ, kiểm tra ràng buộc phân công nếu ngừng kích hoạt, lưu qua {@code positionRepository.save} và trả về {@code PositionDTO}.
     */
    @Transactional
    public PositionDTO updatePosition(Long id, PositionRequestDTO requestDTO) {
        // Khóa timeline phân công để tránh xung đột dữ liệu khi kiểm tra và cập nhật trạng thái chức vụ
        guard.lockTimeline();
        Position position = positionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Khong tim thay chuc vu co ID: " + id));

        String code = requestDTO.getPositionCode().trim();
        // Theo thiet ke hien tai, ma chuc vu la co dinh, khong sua qua PUT.
        if (!position.getPositionCode().equals(code)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Khong duoc thay doi ma chuc vu khi cap nhat");
        }

        position.setPositionName(requestDTO.getPositionName().trim());
        position.setDescription(requestDTO.getDescription()); // null -> xoa mo ta

        // Kiểm tra điều kiện nghiệp vụ khi có yêu cầu cập nhật trạng thái hoạt động
        if (requestDTO.getIsActive() != null) {
            // Chặn ngừng kích hoạt chức vụ hệ thống mặc định TRUONG_PHONG
            if (AssignmentGuardService.HEAD_CODE.equals(position.getPositionCode()) && !requestDTO.getIsActive()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Không ngừng sử dụng chức vụ hệ thống TRUONG_PHONG");
            }
            // Nếu chuyển sang ngừng hoạt động, phải đảm bảo không còn nhân viên nào đang giữ chức vụ này
            if (!requestDTO.getIsActive()) guard.requireNoPositionAssignments(id, LocalDate.now(clock));
            position.setIsActive(requestDTO.getIsActive());
        }

        position.setUpdatedAt(LocalDateTime.now(clock.withZone(ZoneOffset.UTC)));
        return convertToDTO(positionRepository.save(position));
    }

    /**
     * Chức năng: Xóa mềm chức vụ (chuyển {@code isActive = false}) thay vì xóa vật lý khỏi cơ sở dữ liệu.
     * Đầu vào & Annotation: {@code id} chức vụ cần ngừng sử dụng; {@code @Transactional} đảm bảo tính toàn vẹn giao dịch.
     * Xử lý & Kết quả: Khóa timeline qua {@code guard}, chặn xóa chức vụ hệ thống {@code TRUONG_PHONG}, kiểm tra hết phân công hiệu lực rồi lưu trạng thái mới qua {@code positionRepository.save}.
     */
    @Transactional
    public void deletePosition(Long id) {
        // Khóa timeline phân công để kiểm tra an toàn trước khi ngừng sử dụng chức vụ
        guard.lockTimeline();
        Position position = positionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Khong tim thay chuc vu co ID: " + id));

        // Xoa mem: khong xoa ban ghi khoi SQL Server.
        // Không cho phép xóa chức vụ hệ thống TRUONG_PHONG và kiểm tra không còn nhân viên nào đang đảm nhiệm
        if (AssignmentGuardService.HEAD_CODE.equals(position.getPositionCode())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Không ngừng sử dụng chức vụ hệ thống TRUONG_PHONG");
        }
        guard.requireNoPositionAssignments(id, LocalDate.now(clock));
        position.setIsActive(false);
        position.setUpdatedAt(LocalDateTime.now(clock.withZone(ZoneOffset.UTC)));
        positionRepository.save(position);
    }

    /**
     * Chức năng: Lấy danh sách chức vụ có phân trang (không kèm bộ lọc tìm kiếm).
     * Đầu vào & Annotation: {@code page} số trang, {@code size} kích thước trang; {@code @Transactional(readOnly = true)} chỉ đọc.
     * Xử lý & Kết quả: Ủy quyền cho {@link #searchPositions} với bộ lọc rỗng và trả về {@code Page<PositionDTO>}.
     */
    @Transactional(readOnly = true)
public Page<PositionDTO> getPositionsPage(int page, int size) {
    return searchPositions(null, null, page, size);
}

/**
 * Chức năng: Tìm kiếm và lọc danh sách chức vụ có phân trang theo từ khóa và trạng thái hoạt động.
 * Đầu vào & Annotation: {@code keyword} từ khóa mã/tên, {@code active} trạng thái lọc, {@code page}, {@code size}; {@code @Transactional(readOnly = true)} chỉ đọc.
 * Xử lý & Kết quả: Nếu có {@code keyword} thì lọc bằng {@code PersonnelSearch} để hỗ trợ tiếng Việt không dấu; nếu không thì gọi {@code positionRepository.search} và trả về {@code Page<PositionDTO>}.
 */
@Transactional(readOnly = true)
public Page<PositionDTO> searchPositions(String keyword, Boolean active, int page, int size) {
    // Khi có từ khóa: tải danh sách sắp xếp giảm dần theo ID, lọc theo trạng thái và PersonnelSearch để hỗ trợ tìm kiếm linh hoạt rồi tự phân trang
    if(keyword!=null&&!keyword.isBlank()){
        PagingUtils.create(page,size,Sort.unsorted());
        var rows=positionRepository.findAll(Sort.by(Sort.Direction.DESC,"positionId")).stream()
            .filter(row->active==null||active.equals(row.getIsActive()))
            .filter(row->com.hrm.util.PersonnelSearch.matches(keyword,row.getPositionCode(),row.getPositionName()))
            .map(this::convertToDTO).toList();
        return com.hrm.util.PersonnelSearch.page(rows,page,size);
    }
    // Khi không có từ khóa: truy vấn phân trang trực tiếp dưới cơ sở dữ liệu theo trạng thái active
    String pattern = keyword == null || keyword.isBlank() ? null : "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
    return positionRepository.search(pattern, active,
            PagingUtils.create(
                    page,
                    size,
                    Sort.by(Sort.Direction.DESC, "positionId")
            )
    ).map(this::convertToDTO);
}
}
