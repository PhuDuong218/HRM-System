package com.hrm.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;
import com.hrm.dto.*;
import com.hrm.enums.ContractStatus;
import com.hrm.enums.EmploymentStatus;
import com.hrm.exception.BusinessException;
import com.hrm.model.Contract;
import com.hrm.model.ContractType;
import com.hrm.model.Employee;
import com.hrm.repository.ContractRepository;
import com.hrm.repository.ContractTypeRepository;
import com.hrm.repository.EmployeeRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service lõi quản lý hợp đồng lao động: tra cứu chi tiết, tìm kiếm phân trang theo phạm vi nhân sự,
 * xem lịch sử thay đổi và tạo hợp đồng mới.
 * {@code @Service}: Đăng ký bean nghiệp vụ; {@code @Transactional(readOnly = true)}: mặc định chỉ đọc cho toàn class.
 */
@Service
@Transactional(readOnly = true)
public class ContractService {
    @org.springframework.beans.factory.annotation.Autowired private PersonnelScopeService personnelScope;
    @org.springframework.beans.factory.annotation.Autowired private ContractNumberService numbers;
    private final ContractRepository contracts;
    private final ContractTypeRepository types;
    private final EmployeeRepository employees;
    private final ContractAuditService audit;
    private final PayrollHistoryGuard historyGuard;
    private final ContractTermPolicy termPolicy;

    /**
     * Chức năng: Khởi tạo {@code ContractService} với các repository, audit, bảo vệ kỳ lương và chính sách thời hạn hợp đồng.
     */
    public ContractService(ContractRepository contracts, ContractTypeRepository types,
            EmployeeRepository employees, ContractAuditService audit,
            PayrollHistoryGuard historyGuard, ContractTermPolicy termPolicy) {
        this.contracts = contracts;
        this.types = types;
        this.employees = employees;
        this.audit = audit;
        this.historyGuard = historyGuard; this.termPolicy=termPolicy;
    }

    /**
     * Chức năng: Lấy lịch sử thay đổi (audit log) của một hợp đồng theo ID.
     * Xử lý & Kết quả: Xác nhận hợp đồng tồn tại qua {@link #require(Long)} rồi trả về danh sách từ {@code audit.history(id)}.
     */
    public java.util.List<ContractAuditService.HistoryEntry> history(Long id) {
        require(id);
        return audit.history(id);
    }

    /**
     * Chức năng: Lấy thông tin chi tiết một hợp đồng theo ID và chuyển sang DTO {@code ContractResponse}.
     */
    public ContractResponse getOne(Long id) {
        return toResponse(require(id));
    }

    /**
     * Chức năng: Tìm kiếm hợp đồng phân trang theo nhân viên, trạng thái, từ khóa và khoảng ngày bắt đầu.
     * Đầu vào: Các bộ lọc {@code employeeId}, {@code status}, {@code q}, {@code from}, {@code to} cùng {@code page}, {@code size}.
     * Xử lý & Kết quả: Kiểm tra tham số hợp lệ, escape ký tự wildcard SQL Server cho {@code LIKE},
     * tự động giới hạn phạm vi nhân viên nếu là tài khoản HR và trả về {@code PageResponse<ContractResponse>}.
     */
    public PageResponse<ContractResponse> search(
            Long employeeId, ContractStatus status, String q, LocalDate from, LocalDate to,
            int page, int size) {
        // Kiểm tra tính hợp lệ của tham số phân trang, bộ lọc và khoảng thời gian
        if (page < 0 || size < 1 || size > 100) {
            throw error(HttpStatus.BAD_REQUEST, "page >= 0; size từ 1 đến 100");
        }
        if (employeeId != null && employeeId <= 0) {
            throw error(HttpStatus.BAD_REQUEST, "employeeId phải dương");
        }
        if (q != null && q.length() > 50) {
            throw error(HttpStatus.BAD_REQUEST, "Từ khóa tối đa 50 ký tự");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw error(HttpStatus.BAD_REQUEST, "Từ ngày phải nhỏ hơn hoặc bằng đến ngày.");
        }
        // Escape wildcard để tìm theo nội dung literal, gồm cả '[' của SQL Server.
        String term = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        String pattern = "%" + term.replace("!", "!!").replace("%", "!%")
                .replace("_", "!_").replace("[", "![") + "%";
        var pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "startDate", "contractId"));
        // Nếu người dùng thuộc vai trò HR thì chỉ truy vấn trong danh sách nhân viên thuộc phạm vi quản lý
        var result = PersonnelScopeService.isHr()
                ? contracts.searchScoped(employeeId, status, pattern, from, to, personnelScope.employees(), pageable)
                : contracts.search(employeeId, status, pattern, from, to, pageable);
        return new PageResponse<>(result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    /**
     * Chức năng: Tạo mới hợp đồng đã ký ({@code DA_KY}) cho nhân viên.
     * Annotation: {@code @Transactional} đảm bảo khóa nhân viên, kiểm tra kỳ lương, lưu hợp đồng và ghi audit cùng transaction.
     * Xử lý & Kết quả: Khóa bi quan nhân viên, chuẩn hóa ngày kết thúc qua {@link #prepare}, kiểm tra {@code historyGuard.assertMutable},
     * lưu bản ghi qua {@link #createRecord}, ghi audit {@code CONTRACT_CREATE} và trả về {@code ContractResponse}.
     */
    @Transactional
    public ContractResponse create(ContractCreateRequest request) {
        Employee employee = lockEmployee(request.employeeId());
        request = prepare(request);

        historyGuard.assertMutable(request.employeeId(), request.startDate(), request.endDate());

        Contract saved = createRecord(employee, request);
        audit.record("CONTRACT_CREATE", saved.getContractId(),
                "Ghi nhận hợp đồng đã ký", null, snapshot(saved));
        return toResponse(saved);
    }

    /**
     * Chức năng: Chuẩn hóa dữ liệu tạo hợp đồng, tự động tính {@code endDate} theo cấu hình loại hợp đồng qua {@code ContractGeneratedFields}.
     */
    public ContractCreateRequest prepare(ContractCreateRequest request){
        ContractType type=types.findById(request.contractTypeId()).orElseThrow(()->error(HttpStatus.NOT_FOUND,"Không tìm thấy loại hợp đồng"));
        return new ContractCreateRequest(request.employeeId(),request.contractTypeId(),null,request.signedDate(),request.startDate(),ContractGeneratedFields.endDate(type.getTermKind(),type.getMaxMonths(),request.startDate(),request.endDate()),request.probationGroup());
    }

    /**
     * Chức năng: Kiểm tra toàn bộ điều kiện nghiệp vụ và lưu thực thể {@code Contract} mới xuống cơ sở dữ liệu.
     * Xử lý & Kết quả: Xác nhận nhân viên {@code DANG_LAM}, loại hợp đồng đang hoạt động, không chồng chéo thời hạn,
     * đạt chính sách chuỗi hợp đồng ({@code termPolicy.validate}), cấp số hợp đồng tự động từ {@code numbers.next} và lưu DB.
     */
    private Contract createRecord(Employee employee, ContractCreateRequest request) {
        // Chỉ tạo hợp đồng cho nhân viên đang làm việc và loại hợp đồng còn hoạt động
        if (employee.getEmploymentStatus() != EmploymentStatus.DANG_LAM) {
            throw error(HttpStatus.CONFLICT, "Nhân viên không còn đang làm việc");
        }
        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            throw error(HttpStatus.BAD_REQUEST, "Ngày kết thúc không được trước ngày bắt đầu");
        }
        ContractType type = types.findById(request.contractTypeId())
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Không tìm thấy loại hợp đồng"));
        if (!Boolean.TRUE.equals(type.getIsActive())) {
            throw error(HttpStatus.CONFLICT, "Loại hợp đồng đã ngừng sử dụng");
        }
        // Ngăn chồng chéo thời hạn với hợp đồng đã có và kiểm tra quy tắc chuỗi/thời hạn hợp đồng
        if (contracts.countOverlapping(employee.getEmployeeId(),
                request.startDate(), request.endDate()) > 0) {
            throw error(HttpStatus.CONFLICT, "Thời hạn chồng với hợp đồng đã có");
        }
        termPolicy.validate(employee.getEmployeeId(),type,request);
        String number = numbers.next(type.getTypeCode());
        if(contracts.existsByContractNumber(number))throw error(HttpStatus.CONFLICT,"Số hợp đồng đã tồn tại; cần kiểm tra bộ cấp số");
        Contract entity = new Contract();
        entity.setEmployee(employee);
        entity.setProbationGroup(request.probationGroup());
        entity.setContractType(type);
        entity.setContractNumber(number);
        entity.setSignedDate(request.signedDate());
        entity.setStartDate(request.startDate());
        entity.setEndDate(request.endDate());
        entity.setStatus(ContractStatus.DA_KY);
        entity.setCreatedAt(LocalDateTime.now());
        return contracts.saveAndFlush(entity);
    }

    /**
     * Chức năng: Khóa bi quan ({@code FOR UPDATE}) bản ghi nhân viên theo ID để tránh tạo hợp đồng trùng lặp đồng thời.
     */
    private Employee lockEmployee(Long id) {
        return employees.findByIdForUpdate(id)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên"));
    }

    /**
     * Chức năng: Tìm hợp đồng theo ID, ném {@code 404 Not Found} nếu không tồn tại.
     */
    private Contract require(Long id) {
        return contracts.findById(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Không tìm thấy hợp đồng"));
    }

    /**
     * Chức năng: Tạo nhanh {@code BusinessException} với mã trạng thái HTTP và thông báo lỗi tương ứng.
     */
    private BusinessException error(HttpStatus status, String message) {
        return new BusinessException(status, message);
    }

    /**
     * Chức năng: Chuyển đổi entity {@code Contract} sang DTO {@code ContractResponse} trả về cho tầng API.
     */
    private ContractResponse toResponse(Contract c) {
        return new ContractResponse(c.getContractId(), c.getEmployee().getEmployeeId(),
                c.getEmployee().getEmployeeCode(), c.getEmployee().getFullName(),
                c.getContractType().getContractTypeId(), c.getContractType().getTypeName(),
                c.getContractNumber(), c.getSignedDate(), c.getStartDate(),
                c.getEndDate(), c.getStatus(), c.getContractType().getTermKind(), c.getProbationGroup(),
                c.getTerminationReasonType());
    }

    /**
     * Chức năng: Tạo chuỗi JSON tóm tắt thông tin chính của hợp đồng để lưu vết trước/sau trong audit log.
     */
    // JSON chỉ chứa ID, LocalDate và enum do hệ thống quản lý; không nối chuỗi
    // người dùng.
    private String snapshot(Contract c) {
        return "{\"contractId\":" + c.getContractId()
                + ",\"employeeId\":" + c.getEmployee().getEmployeeId()
                + ",\"startDate\":\"" + c.getStartDate() + "\""
                + ",\"endDate\":" + (c.getEndDate() == null ? "null" : "\"" + c.getEndDate() + "\"")
                + ",\"status\":\"" + c.getStatus().name() + "\"}";
    }

}
