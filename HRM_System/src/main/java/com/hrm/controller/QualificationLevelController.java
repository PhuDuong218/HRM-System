package com.hrm.controller;

import java.security.Principal;
import com.hrm.dto.*;
import com.hrm.service.*;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Controller REST quản lý danh mục trình độ chuyên môn / bằng cấp nhân sự.
 * Đường dẫn gốc: /qualification-levels.
 * Annotation: @RestController (API trả JSON), @RequestMapping (khai báo đường dẫn gốc).
 */
@RestController
@RequestMapping("/qualification-levels")
public class QualificationLevelController {
    private final QualificationLevelService service;
    private final PersonnelAccessService access;
    private final PersonnelCatalogService writes;
    /**
     * Khởi tạo controller với các service nghiệp vụ trình độ, kiểm tra quyền truy cập và ghi audit danh mục.
     */
    public QualificationLevelController(QualificationLevelService service,PersonnelAccessService access,PersonnelCatalogService writes){this.service=service;this.access=access;this.writes=writes;}
    /**
     * Chức năng: Lấy danh sách phân trang trình độ chuyên môn (GET /qualification-levels khi không có keyword và active).
     * Đầu vào: @RequestParam page (mặc định 0), size (mặc định 10) và Principal p để xác thực người gọi.
     * Xử lý & Kết quả: Kiểm tra quyền qua access.actor(p), gọi service.getLevelsPage trả về Page<QualificationLevelDTO>.
     */
    @GetMapping(params={"!keyword","!active"}) public Page<QualificationLevelDTO> getAllQualificationLevels(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size,Principal p){access.actor(p);return service.getLevelsPage(page,size);}
    /**
     * Chức năng: Lấy chi tiết một trình độ chuyên môn theo ID (GET /qualification-levels/{id}).
     * Đầu vào: @PathVariable Long id và Principal p.
     * Xử lý & Kết quả: Kiểm tra quyền qua access.actor(p), gọi service.getQualificationLevelById trả về QualificationLevelDTO.
     */
    @GetMapping("/{id}") public QualificationLevelDTO getQualificationLevelById(@PathVariable Long id,Principal p){access.actor(p);return service.getQualificationLevelById(id);}
    /**
     * Chức năng: Thêm mới trình độ chuyên môn (POST /qualification-levels, trả mã 201 CREATED).
     * Đầu vào: @Valid @RequestBody QualificationLevelRequestDTO request và Principal p.
     * Xử lý & Kết quả: Thực hiện qua writes.write (kiểm tra quyền, ghi log QUALIFICATION_LEVEL_CREATE) và gọi service.addQualificationLevel.
     */
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public QualificationLevelDTO addQualificationLevel(@Valid @RequestBody QualificationLevelRequestDTO request,Principal p){return writes.write(p,"qualification_levels",null,"QUALIFICATION_LEVEL_CREATE",()->service.addQualificationLevel(request),dto->dto.qualificationLevelId());}
    /**
     * Chức năng: Cập nhật thông tin trình độ chuyên môn (PUT /qualification-levels/{id}).
     * Đầu vào: @PathVariable Long id, @Valid @RequestBody QualificationLevelRequestDTO request và Principal p.
     * Xử lý & Kết quả: Thực hiện qua writes.write (ghi log QUALIFICATION_LEVEL_UPDATE) và gọi service.updateQualificationLevel.
     */
    @PutMapping("/{id}") public QualificationLevelDTO updateQualificationLevel(@PathVariable Long id,@Valid @RequestBody QualificationLevelRequestDTO request,Principal p){return writes.write(p,"qualification_levels",id,"QUALIFICATION_LEVEL_UPDATE",()->service.updateQualificationLevel(id,request),dto->dto.qualificationLevelId());}
    /**
     * Chức năng: Ngừng kích hoạt trình độ chuyên môn theo ID (DELETE /qualification-levels/{id}, trả mã 204 NO_CONTENT).
     * Đầu vào: @PathVariable Long id và Principal p.
     * Xử lý & Kết quả: Thực hiện qua writes.write (ghi log QUALIFICATION_LEVEL_DEACTIVATE) và gọi service.deleteQualificationLevel.
     */
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteQualificationLevel(@PathVariable Long id,Principal p){writes.write(p,"qualification_levels",id,"QUALIFICATION_LEVEL_DEACTIVATE",()->{service.deleteQualificationLevel(id);return id;},val->val);}

    /**
     * Chức năng: Tìm kiếm và lọc trình độ chuyên môn có phân trang (GET /qualification-levels).
     * Đầu vào: @RequestParam page, size, keyword (tùy chọn), active (tùy chọn) và Principal p.
     * Xử lý & Kết quả: Kiểm tra quyền qua access.actor(p), gọi service.searchLevels trả về Page<QualificationLevelDTO>.
     */
    @GetMapping
    public Page<QualificationLevelDTO> search(@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="10") int size, @RequestParam(required=false) String keyword,
            @RequestParam(required=false) Boolean active, Principal p) {
        access.actor(p);
        return service.searchLevels(keyword,active,page,size);
    }
}
