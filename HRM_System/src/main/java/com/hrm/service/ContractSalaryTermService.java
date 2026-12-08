package com.hrm.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import com.hrm.dto.*;
import com.hrm.enums.ContractStatus;
import com.hrm.exception.BusinessException;
import com.hrm.model.Contract;
import com.hrm.model.ContractSalaryTerm;
import com.hrm.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Salary terms include both effective dates. A null end is bounded by the contract, if finite. */
/**
 * Service quản lý các mốc điều khoản lương theo thời gian gắn với từng hợp đồng lao động
 * (tra cứu, tạo mới, sửa/xóa mốc tương lai và điều chỉnh mức lương mới không ghi đè lịch sử).
 * {@code @Service}: Đăng ký bean nghiệp vụ; {@code @Transactional(readOnly=true)}: mặc định chỉ đọc,
 * các thao tác ghi dữ liệu sẽ bật {@code @Transactional} riêng.
 */
@Service
@Transactional(readOnly=true)
public class ContractSalaryTermService {
    private final ContractRepository contracts;
    private final EmployeeRepository employees;
    private final ContractSalaryTermRepository terms;
    private final PayrollHistoryGuard guard;
    private final BusinessAuditService audit;
    private final Clock clock;
    @PersistenceContext private EntityManager em;

    /**
     * Chức năng: Khởi tạo service điều khoản lương với các repository, {@code PayrollHistoryGuard}, {@code BusinessAuditService} và {@code Clock}.
     */
    public ContractSalaryTermService(ContractRepository contracts, EmployeeRepository employees,
        ContractSalaryTermRepository terms, PayrollHistoryGuard guard,
        BusinessAuditService audit, Clock clock) {
        this.contracts=contracts; this.employees=employees; this.terms=terms;
        this.guard=guard; this.audit=audit; this.clock=clock;
    }

    /**
     * Chức năng: Liệt kê toàn bộ mốc lương của hợp đồng theo thứ tự ngày hiệu lực tăng dần.
     * Xử lý & Kết quả: Kiểm tra tồn tại hợp đồng qua {@link #requireContract}, truy vấn và ánh xạ sang {@code SalaryTermResponse}.
     */
    public List<SalaryTermResponse> list(Long contractId) {
        requireContract(contractId);
        return terms.findByContract_ContractIdOrderByEffectiveFromAsc(contractId)
                .stream().map(this::dto).toList();
    }

    /**
     * Chức năng: Lấy chi tiết một mốc lương thuộc hợp đồng theo ID.
     * Xử lý & Kết quả: Kiểm tra tồn tại hợp đồng và mốc lương thuộc đúng hợp đồng đó, trả về {@code SalaryTermResponse}.
     */
    public SalaryTermResponse get(Long contractId, Long id) {
        requireContract(contractId);
        return dto(requireTerm(contractId,id));
    }

    /**
     * Chức năng: Tạo mới một mốc lương cho hợp đồng đang hiệu lực ({@code DA_KY}).
     * Annotation: {@code @Transactional} đảm bảo kiểm tra khóa lương, lưu mốc mới và ghi audit nguyên tử.
     * Xử lý & Kết quả: Khóa hợp đồng, kiểm tra nghiệp vụ ({@link #validate}), chống chồng khoảng thời gian ({@link #assertNoOverlap}),
     * kiểm tra kỳ lương đã chốt qua {@code guard.assertMutable}, lưu DB và ghi audit {@code SALARY_TERM_CREATE}.
     */
    @Transactional
    public SalaryTermResponse create(Long contractId, SalaryTermRequest request) {
        Contract c=lockContract(contractId);
        validate(c,request);
        assertNoOverlap(c,request,null);
        guard.assertMutable(c.getEmployee().getEmployeeId(), request.effectiveFrom(),
                applicableEnd(c,request.effectiveTo()));
        ContractSalaryTerm t=new ContractSalaryTerm();
        t.setContract(c); apply(t,request); t.setCreatedAt(LocalDateTime.now(clock));
        terms.saveAndFlush(t);
        var after=dto(t);
        audit.record("contract_salary_terms", t.getSalaryTermId(), "SALARY_TERM_CREATE",
                request.reason().trim(), null, after);
        return after;
    }

    /**
     * Chức năng: Cập nhật thông tin một mốc lương có hiệu lực trong tương lai (chưa bắt đầu áp dụng).
     * Annotation: {@code @Transactional} đảm bảo cập nhật và ghi audit đồng bộ.
     * Xử lý & Kết quả: Khóa hợp đồng, xác thực cả mốc cũ và mốc mới đều nằm trong tương lai, kiểm tra không chồng chéo
     * và không chạm kỳ lương đã chốt ở cả khoảng cũ lẫn khoảng mới, sau đó lưu và ghi audit {@code SALARY_TERM_UPDATE}.
     */
    @Transactional
    public SalaryTermResponse updateFuture(Long contractId, Long id, SalaryTermRequest request) {
        Contract c=lockContract(contractId);
        ContractSalaryTerm t=requireTerm(contractId,id); em.refresh(t);
        assertFuture(t);
        if (!request.effectiveFrom().isAfter(LocalDate.now(clock))) {
            throw error("Bản sửa cũng phải bắt đầu trong tương lai");
        }
        validate(c,request); assertNoOverlap(c,request,id);
        guard.assertMutable(c.getEmployee().getEmployeeId(), t.getEffectiveFrom(),
                applicableEnd(c,t.getEffectiveTo()));
        guard.assertMutable(c.getEmployee().getEmployeeId(), request.effectiveFrom(),
                applicableEnd(c,request.effectiveTo()));
        var before=dto(t);
        apply(t,request); t.setUpdatedAt(LocalDateTime.now(clock)); terms.saveAndFlush(t);
        var after=dto(t);
        audit.record("contract_salary_terms",id,"SALARY_TERM_UPDATE",request.reason().trim(),before,after);
        return after;
    }

    /**
     * Chức năng: Xóa một mốc lương trong tương lai kèm lý do bắt buộc (tối đa 500 ký tự).
     * Annotation: {@code @Transactional} đảm bảo xóa bản ghi và ghi audit trong cùng transaction.
     * Xử lý & Kết quả: Khóa hợp đồng, xác thực mốc lương ở tương lai, kiểm tra {@code guard.assertMutable}, xóa và ghi audit {@code SALARY_TERM_DELETE}.
     */
    @Transactional
    public void deleteFuture(Long contractId, Long id, String reason) {
        Contract c=lockContract(contractId);
        ContractSalaryTerm t=requireTerm(contractId,id); em.refresh(t); assertFuture(t);
        if (reason==null || reason.isBlank() || reason.length()>500) throw error("Cần lý do <=500 ký tự");
        guard.assertMutable(c.getEmployee().getEmployeeId(),t.getEffectiveFrom(),applicableEnd(c,t.getEffectiveTo()));
        var before=dto(t); terms.delete(t); terms.flush();
        audit.record("contract_salary_terms",id,"SALARY_TERM_DELETE",reason.trim(),before,null);
    }

    /**
     * Chức năng: Điều chỉnh mức lương mới từ một mốc hiện có mà vẫn giữ nguyên lịch sử lương cũ
     * (đóng mốc cũ tại {@code effectiveFrom - 1} và tạo mốc mới nối tiếp).
     * Annotation: {@code @Transactional} đảm bảo đóng mốc cũ, tạo mốc mới và ghi 2 bản ghi audit đồng bộ.
     * Xử lý & Kết quả: Chặn điều chỉnh hồi tố, bắt buộc ngày mới sau ngày bắt đầu cũ và giữ nguyên {@code effectiveTo},
     * kiểm tra kỳ lương đã chốt và trả về {@code SalaryTermResponse} của mốc lương mới.
     */
    @Transactional
    public SalaryTermResponse changeRate(Long contractId, Long id, SalaryTermChangeRequest request) {
        Contract c=lockContract(contractId);
        ContractSalaryTerm old=requireTerm(contractId,id); em.refresh(old);
        SalaryTermRequest next=request.newTerm(); validate(c,next);
        // Không cho phép đổi lương hồi tố hoặc đặt ngày mới không nối tiếp sau ngày bắt đầu cũ
        if (next.effectiveFrom().isBefore(LocalDate.now(clock))) throw error("Không đổi lương hồi tố");
        if (!next.effectiveFrom().isAfter(old.getEffectiveFrom())) throw error("Ngày mới phải sau ngày bắt đầu cũ");
        if (!Objects.equals(next.effectiveTo(),old.getEffectiveTo())) {
            throw error("Đổi lương giữ ngày kết thúc của khoảng cũ");
        }
        LocalDate oldEnd=next.effectiveFrom().minusDays(1);
        // validate đã bảo đảm khoảng mới đúng; bước này cũng bắt ngày mới sau end cũ.
        assertNoOverlap(c,next,id);
        guard.assertMutable(c.getEmployee().getEmployeeId(),next.effectiveFrom(),applicableEnd(c,next.effectiveTo()));
        var before=dto(old);
        old.setEffectiveTo(oldEnd); old.setUpdatedAt(LocalDateTime.now(clock)); terms.saveAndFlush(old);
        ContractSalaryTerm fresh=new ContractSalaryTerm(); fresh.setContract(c); apply(fresh,next);
        fresh.setCreatedAt(LocalDateTime.now(clock)); terms.saveAndFlush(fresh);
        var after=dto(fresh);
        audit.record("contract_salary_terms",id,"SALARY_TERM_CLOSE",next.reason().trim(),before,dto(old));
        audit.record("contract_salary_terms",fresh.getSalaryTermId(),"SALARY_TERM_CREATE",
                "Thay mức từ ID="+id+"; "+next.reason().trim(),null,after);
        return after;
    }

    /**
     * Chức năng: Tìm hợp đồng theo ID, ném {@code 404 Not Found} nếu không tồn tại.
     */
    private Contract requireContract(Long id) {
        return contracts.findById(id).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND,"Không có hợp đồng"));
    }
    /**
     * Chức năng: Lấy hợp đồng và khóa bi quan nhân viên sở hữu hợp đồng, sau đó làm mới dữ liệu hợp đồng từ DB.
     */
    private Contract lockContract(Long id) {
        Contract c=requireContract(id);
        employees.findByIdForUpdate(c.getEmployee().getEmployeeId()).orElseThrow(() ->
                new BusinessException(HttpStatus.NOT_FOUND,"Không có nhân viên"));
        em.refresh(c);
        return c;
    }
    /**
     * Chức năng: Tìm mốc lương thuộc đúng hợp đồng chỉ định, ném {@code 404 Not Found} nếu không khớp.
     */
    private ContractSalaryTerm requireTerm(Long contractId,Long id) {
        return terms.findBySalaryTermIdAndContract_ContractId(id,contractId).orElseThrow(() ->
                new BusinessException(HttpStatus.NOT_FOUND,"Không có mức lương thuộc hợp đồng này"));
    }
    /**
     * Chức năng: Chặn sửa hoặc xóa trực tiếp các mốc lương đã đến/qua ngày hiệu lực (yêu cầu dùng {@code changeRate}).
     */
    private void assertFuture(ContractSalaryTerm t) {
        if (!t.getEffectiveFrom().isAfter(LocalDate.now(clock))) {
            throw error("Không sửa/xóa mức đã hiệu lực; dùng change-rate để tạo dòng mới");
        }
    }
    /**
     * Chức năng: Kiểm tra các ràng buộc nghiệp vụ của mốc lương (lương tham chiếu cho thử việc {@code THU_VIEC},
     * hợp đồng phải ở trạng thái {@code DA_KY} và khoảng ngày lương phải nằm trong thời hạn hợp đồng).
     */
    private void validate(Contract c,SalaryTermRequest r) {
        if(c.getContractType().getTermKind()==com.hrm.enums.ContractTermKind.THU_VIEC) {
            if(r.officialReferenceSalary()==null || r.officialReferenceSalary().signum()<=0 || r.officialReferencePayBasis()==null)
                throw error("Thử việc bắt buộc lương chính thức tham chiếu dương và đơn vị trả lương");
        } else if(r.officialReferenceSalary()!=null || r.officialReferencePayBasis()!=null)
            throw error("Chỉ hợp đồng thử việc được nhập lương tham chiếu");

        if (c.getStatus()!=ContractStatus.DA_KY) throw error("Chỉ ghi mức lương cho hợp đồng DA_KY");
        if (r.effectiveFrom().isBefore(c.getStartDate())) throw error("Mức lương bắt đầu trước hợp đồng");
        if (r.effectiveTo()!=null && r.effectiveTo().isBefore(r.effectiveFrom()))
            throw error("Ngày kết thúc phải từ ngày bắt đầu trở đi.");
        if (c.getEndDate()!=null && (r.effectiveFrom().isAfter(c.getEndDate()) ||
                (r.effectiveTo()!=null && r.effectiveTo().isAfter(c.getEndDate())))) {
            throw error("Khoảng lương vượt thời hạn hợp đồng");
        }
        // effectiveTo null được phép: phạm vi áp dụng vẫn bị giới hạn bởi endDate hợp đồng ở D-08.
    }
    /**
     * Chức năng: Kiểm tra không có mốc lương nào khác của hợp đồng bị chồng lấn khoảng thời gian áp dụng.
     */
    private void assertNoOverlap(Contract c,SalaryTermRequest r,Long exceptId) {
        if (terms.countOverlapping(c.getContractId(),r.effectiveFrom(),r.effectiveTo(),exceptId)>0) {
            throw new BusinessException(HttpStatus.CONFLICT,"Khoảng mức lương bị chồng");
        }
    }
    /**
     * Chức năng: Xác định ngày kết thúc áp dụng thực tế của mốc lương (giới hạn bởi {@code endDate} của hợp đồng nếu có).
     */
    private LocalDate applicableEnd(Contract c,LocalDate end) {
        if (end==null) return c.getEndDate();
        return c.getEndDate()==null || end.isBefore(c.getEndDate()) ? end : c.getEndDate();
    }
    /**
     * Chức năng: Sao chép các trường mức lương và lương tham chiếu từ {@code SalaryTermRequest} sang entity {@code ContractSalaryTerm}.
     */
    private void apply(ContractSalaryTerm t,SalaryTermRequest r) {
        t.setEffectiveFrom(r.effectiveFrom()); t.setEffectiveTo(r.effectiveTo());
        t.setBaseSalary(r.baseSalary()); t.setPayBasis(r.payBasis()); t.setDocumentReference(r.documentReference());
        t.setOfficialReferenceSalary(r.officialReferenceSalary());t.setOfficialReferencePayBasis(r.officialReferencePayBasis());
    }
    /**
     * Chức năng: Chuyển đổi entity {@code ContractSalaryTerm} sang DTO {@code SalaryTermResponse} kèm danh sách cảnh báo nghiệp vụ.
     */
    private SalaryTermResponse dto(ContractSalaryTerm t) {
        return new SalaryTermResponse(t.getSalaryTermId(),t.getContract().getContractId(),
                t.getEffectiveFrom(),t.getEffectiveTo(),t.getBaseSalary(),t.getPayBasis(),t.getDocumentReference(),
                t.getOfficialReferenceSalary(),t.getOfficialReferencePayBasis(),warnings(t));
    }
    /**
     * Chức năng: Tạo cảnh báo nghiệp vụ cho hợp đồng thử việc (thiếu lương tham chiếu, khác {@code payBasis},
     * hoặc lương thử việc thấp hơn 85% lương chính thức tham chiếu theo quy định).
     */
    private List<String> warnings(ContractSalaryTerm t) {
        if(t.getContract().getContractType().getTermKind()!=com.hrm.enums.ContractTermKind.THU_VIEC) return List.of();
        if(t.getOfficialReferenceSalary()==null || t.getOfficialReferencePayBasis()==null) return List.of("Thiếu lương tham chiếu trong dữ liệu thử việc cũ");
        if(t.getPayBasis()!=t.getOfficialReferencePayBasis()) return List.of("Không so sánh được: khác pay_basis; không tự quy đổi");
        if(t.getBaseSalary().multiply(new java.math.BigDecimal("100")).compareTo(t.getOfficialReferenceSalary().multiply(new java.math.BigDecimal("85")))<0)
            return List.of("Lương thử việc dưới 85% lương chính thức tham chiếu");
        return List.of();
    }
    /**
     * Chức năng: Tạo nhanh {@code BusinessException} với mã lỗi {@code 400 Bad Request}.
     */
    private BusinessException error(String message) { return new BusinessException(HttpStatus.BAD_REQUEST,message); }
}
