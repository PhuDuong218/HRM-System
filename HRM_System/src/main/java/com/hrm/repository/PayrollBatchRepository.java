package com.hrm.repository;

import com.hrm.enums.BatchStatus;
import com.hrm.model.PayrollBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository JPA quản lý các đợt/phiên bản tính lương ({@link PayrollBatch}) theo từng kỳ lương.
 * Kế thừa {@link JpaRepository} phục vụ tạo bảng lương nháp, chốt và công bố lương; {@code @Repository} đánh dấu bean tầng truy xuất dữ liệu.
 */
@Repository
public interface PayrollBatchRepository extends JpaRepository<PayrollBatch, Long> {

    /**
     * Chức năng: Lấy thông tin đợt lương theo ID và đặt khóa ghi bi quan ({@code PESSIMISTIC_WRITE}) để chống xung đột khi tính toán, chốt hoặc công bố đồng thời.
     * Đầu vào: {@code @Param("id")} là ID đợt lương; sử dụng {@code @Lock} và {@code @Query} JPQL.
     * Xử lý & Kết quả: Khóa bản ghi trong transaction hiện tại, trả về {@code Optional<PayrollBatch>}.
     */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select b from PayrollBatch b where b.batchId=:id")
    Optional<PayrollBatch> findForUpdate(@org.springframework.data.repository.query.Param("id") Long id);

    /**
     * Chức năng: Lấy danh sách toàn bộ các phiên bản đợt lương thuộc một kỳ lương.
     * Đầu vào: {@code periodId} là ID kỳ lương.
     * Xử lý & Kết quả: Truy vấn theo {@code periodId}, trả về {@code List<PayrollBatch>}.
     */
    // Lấy tất cả các phiên bản của một kỳ lương
    List<PayrollBatch> findByPeriodId(Long periodId);

    /**
     * Chức năng: Kiểm tra trong kỳ lương đã có đợt lương ở trạng thái chỉ định (ví dụ {@code NHAP}) hay chưa.
     * Đầu vào: {@code periodId} là ID kỳ lương và {@code status} là trạng thái {@link BatchStatus}.
     * Xử lý & Kết quả: Truy vấn tồn tại theo cặp trường, trả về {@code boolean}.
     */
    // Kiểm tra xem kỳ này đã có bảng lương nháp (NHAP) chưa
    boolean existsByPeriodIdAndStatus(Long periodId, BatchStatus status);

    /**
     * Chức năng: Tìm phiên bản đợt lương mới nhất trong kỳ để xác định số hiệu {@code version_no} tiếp theo khi tạo đợt mới.
     * Đầu vào: {@code periodId} là ID kỳ lương.
     * Xử lý & Kết quả: Sắp xếp giảm dần theo {@code versionNo} và lấy phần tử đầu tiên, trả về {@code Optional<PayrollBatch>}.
     */
    // Tìm phiên bản mới nhất theo kỳ lương để tăng version_no
    Optional<PayrollBatch> findFirstByPeriodIdOrderByVersionNoDesc(Long periodId);

    /**
     * Chức năng: Kiểm tra cặp {@code (periodId, versionNo)} đã tồn tại hay chưa để đảm bảo không trùng số phiên bản trong cùng kỳ lương.
     * Đầu vào: {@code periodId} là ID kỳ lương, {@code versionNo} là số phiên bản.
     * Xử lý & Kết quả: Trả về {@code boolean}.
     */
    // Kiểm tra xem đã tồn tại đúng cặp periodId và versionNo chưa
    boolean existsByPeriodIdAndVersionNo(Long periodId, Integer versionNo);
}