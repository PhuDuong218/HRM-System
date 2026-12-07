package com.hrm.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import com.hrm.model.ContractSalaryTerm;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

/**
 * Repository quản lý các điều khoản/mốc lương theo hợp đồng lao động ({@link ContractSalaryTerm}),
 * hỗ trợ kiểm tra chồng chéo giai đoạn và tra cứu mốc lương áp dụng khi tính lương.
 */
public interface ContractSalaryTermRepository extends JpaRepository<ContractSalaryTerm,Long> {
    /**
     * Chức năng: Lấy toàn bộ điều khoản lương của một hợp đồng, sắp xếp tăng dần theo ngày hiệu lực.
     * Đầu vào: {@code contractId} - mã hợp đồng.
     * Kết quả: Danh sách {@link ContractSalaryTerm} theo thứ tự thời gian.
     */
    List<ContractSalaryTerm> findByContract_ContractIdOrderByEffectiveFromAsc(Long contractId);

    /**
     * Chức năng: Lấy danh sách điều khoản lương theo hợp đồng và đúng nhân viên sở hữu hợp đồng đó.
     * Đầu vào: {@code contractId} và {@code employeeId}.
     * Kết quả: Danh sách {@link ContractSalaryTerm} sắp xếp theo {@code effectiveFrom} và {@code salaryTermId}.
     */
    List<ContractSalaryTerm> findByContract_ContractIdAndContract_Employee_EmployeeIdOrderByEffectiveFromAscSalaryTermIdAsc(
            Long contractId, Long employeeId);

    /**
     * Chức năng: Tìm một điều khoản lương cụ thể thuộc hợp đồng chỉ định.
     * Đầu vào: {@code id} (salaryTermId) và {@code contractId}.
     * Kết quả: {@link Optional} chứa {@link ContractSalaryTerm} nếu khớp cả hai ID.
     */
    Optional<ContractSalaryTerm> findBySalaryTermIdAndContract_ContractId(Long id, Long contractId);

    /**
     * Chức năng: Đếm số điều khoản lương trong cùng hợp đồng có khoảng thời gian bị chồng chéo.
     * Đầu vào: {@code @Query} lọc theo {@code contractId}, khoảng [{@code from}, {@code to}] và loại trừ {@code exceptId} khi cập nhật.
     * Kết quả: Số lượng điều khoản bị trùng thời gian hiệu lực.
     */
    @Query("""
        select count(t) from ContractSalaryTerm t
        where t.contract.contractId=:contractId
          and (:exceptId is null or t.salaryTermId<>:exceptId)
          and (t.effectiveTo is null or t.effectiveTo>=:fromDate)
          and (:toDate is null or t.effectiveFrom<=:toDate)
        """)
    long countOverlapping(@Param("contractId") Long contractId,
        @Param("fromDate") LocalDate from, @Param("toDate") LocalDate to,
        @Param("exceptId") Long exceptId);

    /**
     * Chức năng: Lấy các điều khoản lương của nhân viên có hiệu lực giao với khoảng thời gian tính lương.
     * Đầu vào: {@code @EntityGraph} tải sẵn {@code contract} và {@code contract.employee}; {@code @Query} lọc theo {@code employeeId}, {@code from}, {@code to}.
     * Kết quả: Danh sách {@link ContractSalaryTerm} áp dụng trong khoảng thời gian yêu cầu.
     */
    @EntityGraph(attributePaths={"contract", "contract.employee"})
    @Query("""
        select t from ContractSalaryTerm t
        where t.contract.employee.employeeId=:employeeId
          and t.effectiveFrom<=:toDate
          and (t.effectiveTo is null or t.effectiveTo>=:fromDate)
        """)
    List<ContractSalaryTerm> findIntersecting(@Param("employeeId") Long employeeId,
        @Param("fromDate") LocalDate from, @Param("toDate") LocalDate to);
}
