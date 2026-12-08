package com.hrm.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import com.hrm.dto.SalaryRateSegment;
import com.hrm.exception.BusinessException;
import com.hrm.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service tính toán và tra cứu mức lương hiệu lực của nhân viên theo hợp đồng lao động.
 * Đánh dấu @Service để Spring quản lý như một bean xử lý nghiệp vụ tầng service.
 */
@Service
public class SalaryRateService {
    private final EmployeeRepository employees;
    private final ContractRepository contracts;
    private final ContractSalaryTermRepository terms;

    /**
     * Khởi tạo service với các repository truy xuất nhân viên, hợp đồng và điều khoản lương.
     */
    public SalaryRateService(EmployeeRepository employees,ContractRepository contracts,
                             ContractSalaryTermRepository terms) {
        this.employees=employees; this.contracts=contracts; this.terms=terms;
    }

    /**
     * Chức năng: Lấy thông tin mức lương áp dụng cho nhân viên tại một ngày cụ thể.
     * Đầu vào / Annotation: employeeId (ID nhân viên), date (ngày tra cứu); @Transactional giữ giao dịch đọc nhất quán.
     * Xử lý & Kết quả: Gọi getRatesForPeriod với khoảng 1 ngày và trả về phân đoạn SalaryRateSegment duy nhất.
     */
    @Transactional
    public SalaryRateSegment getRateAt(Long employeeId,LocalDate date) {
        return getRatesForPeriod(employeeId,date,date).getFirst();
    }

    /**
     * Chức năng: Tổng hợp danh sách các phân đoạn mức lương (SalaryRateSegment) liên tục của nhân viên trong khoảng ngày.
     * Đầu vào / Annotation: employeeId (ID nhân viên), from/to (khoảng ngày từ-đến); @Transactional đảm bảo khóa đọc hợp lệ.
     * Xử lý & Kết quả: Khóa bản ghi nhân viên, đối chiếu hợp đồng và điều khoản lương từng ngày rồi gộp các ngày cùng mức lương trả về List<SalaryRateSegment>.
     */
    @Transactional
    public List<SalaryRateSegment> getRatesForPeriod(Long employeeId,LocalDate from,LocalDate to) {
        // Kiểm tra khoảng thời gian hợp lệ và giới hạn tối đa 366 ngày mỗi lần truy vấn
        if (from==null || to==null || to.isBefore(from) || ChronoUnit.DAYS.between(from,to)>365) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,"Khoảng đọc phải từ 1 đến 366 ngày");
        }
        // Khóa cả luồng đọc để bộ hợp đồng+mức lương không đổi giữa hai query.
        employees.findByIdForUpdate(employeeId).orElseThrow(() ->
                new BusinessException(HttpStatus.NOT_FOUND,"Không có nhân viên"));
        var contractRows=contracts.findIntersecting(employeeId,from,to);
        var termRows=terms.findIntersecting(employeeId,from,to);
        List<SalaryRateSegment> result=new ArrayList<>();
        int dayCount=Math.toIntExact(ChronoUnit.DAYS.between(from,to))+1;
        for (int offset=0;offset<dayCount;offset++) {
            LocalDate day=from.plusDays(offset);
            // Lọc hợp đồng đang hiệu lực tại ngày đang xét; nghiệp vụ yêu cầu mỗi ngày có đúng 1 hợp đồng
            var activeContracts=contractRows.stream().filter(c ->
                    !day.isBefore(c.getStartDate()) && (c.getEndDate()==null || !day.isAfter(c.getEndDate()))).toList();
            if (activeContracts.size()!=1) {
                throw new BusinessException(HttpStatus.CONFLICT,
                        "Ngày "+day+": cần đúng một hợp đồng, có "+activeContracts.size());
            }
            Long contractId=activeContracts.getFirst().getContractId();
            // Lọc điều khoản lương hiệu lực thuộc hợp đồng đó; mỗi ngày phải khớp đúng 1 mức lương
            var activeTerms=termRows.stream().filter(t ->
                    t.getContract().getContractId().equals(contractId) &&
                    !day.isBefore(t.getEffectiveFrom()) &&
                    (t.getEffectiveTo()==null || !day.isAfter(t.getEffectiveTo()))).toList();
            if (activeTerms.size()!=1) {
                throw new BusinessException(HttpStatus.CONFLICT,
                        "Ngày "+day+": cần đúng một mức lương, có "+activeTerms.size());
            }
            var term=activeTerms.getFirst();
            // Gộp các ngày liên tiếp có cùng salaryTermId thành một phân đoạn lương liên tục
            if (!result.isEmpty() && result.getLast().salaryTermId().equals(term.getSalaryTermId())) {
                var last=result.removeLast();
                result.add(new SalaryRateSegment(employeeId,contractId,term.getSalaryTermId(),
                        last.from(),day,term.getBaseSalary(),term.getPayBasis()));
            } else {
                result.add(new SalaryRateSegment(employeeId,contractId,term.getSalaryTermId(),
                        day,day,term.getBaseSalary(),term.getPayBasis()));
            }
        }
        return List.copyOf(result);
    }
}