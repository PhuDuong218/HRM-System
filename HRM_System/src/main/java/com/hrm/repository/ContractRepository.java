package com.hrm.repository;

import java.time.LocalDate;
import java.util.Optional;
import com.hrm.enums.ContractStatus;
import com.hrm.model.Contract;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

/**
 * Repository quản lý hợp đồng lao động ({@link Contract}),
 * hỗ trợ tra cứu theo nhân viên, tìm kiếm phân quyền, kiểm tra chồng chéo thời gian và quét hợp đồng hết hạn.
 */
public interface ContractRepository extends JpaRepository<Contract, Long> {
    /**
     * Chức năng: Lấy danh sách hợp đồng phân trang của một nhân viên.
     * Đầu vào: {@code @EntityGraph} tải sẵn {@code contractType} để tránh lỗi N+1; lọc theo {@code employeeId} và {@code pageable}.
     * Kết quả: Trang {@link Page} chứa danh sách hợp đồng của nhân viên.
     */
    @EntityGraph(attributePaths = "contractType")
    Page<Contract> findByEmployee_EmployeeId(Long employeeId, Pageable pageable);

    /**
     * Chức năng: Tìm chi tiết một hợp đồng thuộc đúng nhân viên chỉ định.
     * Đầu vào: {@code @EntityGraph} tải sẵn {@code contractType}; lọc theo {@code contractId} và {@code employeeId}.
     * Kết quả: {@link Optional} chứa hợp đồng nếu tồn tại và thuộc nhân viên đó.
     */
    @EntityGraph(attributePaths = "contractType")
    Optional<Contract> findByContractIdAndEmployee_EmployeeId(Long contractId, Long employeeId);

    /**
     * Chức năng: Lấy toàn bộ hợp đồng của nhân viên sắp xếp tăng dần theo ngày bắt đầu và ID hợp đồng.
     * Đầu vào: {@code @EntityGraph} tải sẵn {@code contractType}; tham số {@code employeeId}.
     * Kết quả: Danh sách hợp đồng của nhân viên theo thứ tự thời gian.
     */
    @EntityGraph(attributePaths={"contractType"})
    java.util.List<Contract> findByEmployee_EmployeeIdOrderByStartDateAscContractIdAsc(Long employeeId);

    /**
     * Chức năng: Kiểm tra số hợp đồng đã tồn tại trong hệ thống hay chưa.
     * Đầu vào: {@code contractNumber} - số hợp đồng cần kiểm tra.
     * Kết quả: {@code true} nếu số hợp đồng đã bị trùng.
     */
    boolean existsByContractNumber(String contractNumber);

    /**
     * Chức năng: Tìm kiếm hợp đồng phân trang trên toàn hệ thống theo nhiều tiêu chí.
     * Đầu vào: {@code @EntityGraph} tải kèm {@code employee} và {@code contractType}; {@code @Query} lọc theo {@code employeeId},
     * trạng thái {@code status}, từ khóa {@code pattern} (số HĐ, mã/tên NV, mã/tên loại HĐ) và khoảng ngày [{@code from}, {@code to}].
     * Kết quả: Trang {@link Page} các hợp đồng thỏa điều kiện.
     */
    @EntityGraph(attributePaths = { "employee", "contractType" })
    @Query("""
            select c from Contract c
            where (:employeeId is null or c.employee.employeeId = :employeeId)
              and (:status is null or c.status = :status)
              and (lower(c.contractNumber) like :pattern escape '!'
                or lower(c.employee.employeeCode) like :pattern escape '!'
                or lower(c.employee.fullName) like :pattern escape '!'
                or lower(c.contractType.typeCode) like :pattern escape '!'
                or lower(c.contractType.typeName) like :pattern escape '!')
              and (:fromDate is null or c.endDate is null or c.endDate >= :fromDate)
              and (:toDate is null or c.startDate <= :toDate)
            """)
    Page<Contract> search(
            @Param("employeeId") Long employeeId,
            @Param("status") ContractStatus status,
            @Param("pattern") String pattern,
            @Param("fromDate") LocalDate from,
            @Param("toDate") LocalDate to,
            Pageable pageable);

    /**
     * Chức năng: Tìm kiếm hợp đồng phân trang trong phạm vi danh sách nhân viên được phép truy cập.
     * Đầu vào: Tương tự {@code search} nhưng bổ sung điều kiện {@code c.employee.employeeId in :allowedEmployeeIds} để giới hạn quyền xem.
     * Kết quả: Trang {@link Page} các hợp đồng thuộc phạm vi được phép.
     */
    @EntityGraph(attributePaths = { "employee", "contractType" })
    @Query("""
            select c from Contract c
            where (:employeeId is null or c.employee.employeeId = :employeeId)
              and (:status is null or c.status = :status)
              and (lower(c.contractNumber) like :pattern escape '!'
                or lower(c.employee.employeeCode) like :pattern escape '!'
                or lower(c.employee.fullName) like :pattern escape '!'
                or lower(c.contractType.typeCode) like :pattern escape '!'
                or lower(c.contractType.typeName) like :pattern escape '!')
              and (:fromDate is null or c.endDate is null or c.endDate >= :fromDate)
              and (:toDate is null or c.startDate <= :toDate)
              and c.employee.employeeId in :allowedEmployeeIds
            """)
    Page<Contract> searchScoped(@Param("employeeId") Long employeeId,
            @Param("status") ContractStatus status, @Param("pattern") String pattern,
            @Param("fromDate") LocalDate from, @Param("toDate") LocalDate to,
            @Param("allowedEmployeeIds") java.util.List<Long> allowedEmployeeIds, Pageable pageable);

    /**
     * Chức năng: Đếm số hợp đồng còn hiệu lực (khác trạng thái {@code DA_HUY}) bị chồng chéo thời gian với khoảng ngày mới.
     * Đầu vào: {@code @Query} kiểm tra theo {@code employeeId}, ngày bắt đầu {@code startDate} và ngày kết thúc {@code endDate} (có thể null).
     * Kết quả: Số lượng hợp đồng bị trùng thời gian hiệu lực.
     */
    @Query("""
            select count(c) from Contract c
            where c.employee.employeeId = :employeeId
              and c.status <> com.hrm.enums.ContractStatus.DA_HUY
              and (c.endDate is null or c.endDate >= :startDate)
              and (:endDate is null or c.startDate <= :endDate)
            """)
    long countOverlapping(
            @Param("employeeId") Long employeeId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    /**
     * Chức năng: Đếm số lượng điều khoản lương gắn với một hợp đồng bằng câu lệnh SQL thuần.
     * Đầu vào: {@code @Query(nativeQuery = true)} đếm trên bảng {@code dbo.contract_salary_terms} theo {@code contractId}.
     * Kết quả: Tổng số điều khoản lương của hợp đồng.
     */
    @Query(value = """
            select count_big(*) from dbo.contract_salary_terms
            where contract_id = :contractId
            """, nativeQuery = true)
    long countSalaryTerms(@Param("contractId") Long contractId);

    /**
     * Chức năng: Lấy các hợp đồng (không bị hủy) của nhân viên có hiệu lực giao với khoảng ngày chỉ định.
     * Đầu vào: {@code @Query} lọc theo {@code employeeId} và khoảng [{@code from}, {@code to}].
     * Kết quả: Danh sách hợp đồng giao thời gian phục vụ đối chiếu/tính lương theo kỳ.
     */
    @Query("""
            select c from Contract c
            where c.employee.employeeId=:employeeId
              and c.status <> com.hrm.enums.ContractStatus.DA_HUY
              and c.startDate<=:toDate and (c.endDate is null or c.endDate>=:fromDate)
            """)
    java.util.List<Contract> findIntersecting(@Param("employeeId") Long employeeId,
            @Param("fromDate") LocalDate from, @Param("toDate") LocalDate to);

    /**
     * Chức năng: Lấy danh sách ID các hợp đồng đang ở trạng thái {@code DA_KY} nhưng đã quá hạn theo ngày hiện tại.
     * Đầu vào: {@code @Query} lọc các hợp đồng có {@code endDate < :today}, sắp xếp theo ID và giới hạn kích thước qua {@code pageable}.
     * Kết quả: Danh sách {@code contractId} cần chuyển trạng thái hết hạn theo lô.
     */
    @Query("""
            select c.contractId from Contract c
            where c.status=com.hrm.enums.ContractStatus.DA_KY
              and c.endDate<:today order by c.contractId
            """)
    java.util.List<Long> findExpiredIds(@Param("today") LocalDate today, Pageable pageable);
}
