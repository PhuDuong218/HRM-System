
package com.hrm.repository;

import com.hrm.model.Account;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * Repository thao tác với bảng tài khoản đăng nhập ({@link Account}),
 * hỗ trợ tìm kiếm, kiểm tra trùng lặp, khóa bản ghi và thu hồi JWT.
 */
public interface AccountRepository extends JpaRepository<Account, Long> {

        /**
         * Chức năng: Kiểm tra tên đăng nhập (không phân biệt hoa/thường) đã thuộc về tài khoản khác chưa.
         * Đầu vào: {@code username} cần kiểm tra và {@code accountId} cần loại trừ (khi cập nhật).
         * Kết quả: {@code true} nếu đã tồn tại tài khoản khác dùng username này, ngược lại {@code false}.
         */
        boolean existsByUsernameIgnoreCaseAndAccountIdNot(String username, Long accountId);

        /**
         * Chức năng: Kiểm tra một nhân viên đã được cấp tài khoản đăng nhập hay chưa.
         * Đầu vào: {@code employeeId} của nhân viên.
         * Kết quả: {@code true} nếu nhân viên đã có tài khoản.
         */
        boolean existsByEmployeeId(Long employeeId);

        /**
         * Chức năng: Kiểm tra có tài khoản nào đang gắn với vai trò (Role) chỉ định hay không.
         * Đầu vào: {@code roleId} của vai trò cần kiểm tra (thường dùng trước khi xóa vai trò).
         * Kết quả: {@code true} nếu đang có ít nhất một tài khoản sử dụng vai trò này.
         */
        boolean existsByRoleRoleId(Long roleId);

        /**
         * Chức năng: Tìm kiếm phân trang danh sách tài khoản kết hợp thông tin nhân viên.
         * Đầu vào: {@code @Query} JPQL join với {@code Employee}; lọc theo từ khóa {@code keyword}
         * (tài khoản, mã NV, họ tên dùng escape '!'), trạng thái {@code active}, vai trò {@code roleId} và {@code pageable}.
         * Kết quả: Trang dữ liệu {@link org.springframework.data.domain.Page} chứa các {@link Account} phù hợp.
         */
        @Query("""
                select a from Account a join Employee e on e.employeeId = a.employeeId
                where (:keyword = '' or lower(a.username) like :keyword escape '!'
                       or lower(e.employeeCode) like :keyword escape '!'
                       or lower(e.fullName) like :keyword escape '!')
                  and (:active is null or a.active = :active)
                  and (:roleId is null or a.role.roleId = :roleId)
                """)
        org.springframework.data.domain.Page<Account> search(
                @Param("keyword") String keyword, @Param("active") Boolean active,
                @Param("roleId") Long roleId, org.springframework.data.domain.Pageable pageable);

        /**
         * Chức năng: Tìm kiếm phân trang tài khoản của các nhân viên đang giữ chức vụ Trưởng phòng.
         * Đầu vào: {@code @Query} kiểm tra nhân viên có phân công chức vụ {@code TRUONG_PHONG} còn hiệu lực tại ngày {@code today};
         * lọc thêm theo {@code keyword}, {@code active} và phân trang {@code pageable}.
         * Kết quả: Trang dữ liệu {@link org.springframework.data.domain.Page} các tài khoản trưởng phòng.
         */
        @Query("""
                select a from Account a join Employee e on e.employeeId = a.employeeId
                where (:keyword = '' or lower(a.username) like :keyword escape '!'
                       or lower(e.employeeCode) like :keyword escape '!'
                       or lower(e.fullName) like :keyword escape '!')
                  and (:active is null or a.active = :active)
                  and exists (select head.assignmentId from EmployeeAssignment head join head.position p
                    where head.employee.employeeId = a.employeeId and p.positionCode = 'TRUONG_PHONG'
                      and head.effectiveFrom <= :today and (head.effectiveTo is null or head.effectiveTo > :today))
                """)
        org.springframework.data.domain.Page<Account> searchDepartmentHeads(
                @Param("keyword") String keyword, @Param("active") Boolean active,
                @Param("today") java.time.LocalDate today, org.springframework.data.domain.Pageable pageable);

        /**
         * Chức năng: Tìm tài khoản theo tên đăng nhập chính xác.
         * Đầu vào: {@code username} của người dùng.
         * Kết quả: {@link Optional} chứa {@link Account} nếu tìm thấy.
         */
        Optional<Account> findByUsername(String username);

        /**
         * Chức năng: Lấy tài khoản theo ID kèm khóa ghi để cập nhật an toàn khi có nhiều luồng truy cập.
         * Đầu vào: {@code @Lock(PESSIMISTIC_WRITE)} khóa dòng dữ liệu trong CSDL theo {@code accountId}.
         * Kết quả: {@link Optional} chứa {@link Account} đã được khóa ghi.
         */
        @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
        @Query("select a from Account a where a.accountId = :accountId")
        Optional<Account> findByIdForUpdate(@Param("accountId") Long accountId);

        /**
         * Chức năng: Lấy tài khoản theo tên đăng nhập kèm khóa ghi phục vụ quy trình khôi phục mật khẩu.
         * Đầu vào: {@code @Lock(PESSIMISTIC_WRITE)} khóa bản ghi theo {@code username}.
         * Kết quả: {@link Optional} chứa {@link Account} nếu tồn tại.
         */
        @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
        @Query("select a from Account a where a.username = :username")
        Optional<Account> findByUsernameForRecovery(@Param("username") String username);

        /**
         * Chức năng: Vô hiệu hóa tài khoản theo nhân viên và thu hồi toàn bộ JWT cũ.
         * Đầu vào: {@code @Modifying(clearAutomatically = true, flushAutomatically = true)} cập nhật trực tiếp DB theo {@code employeeId}.
         * Kết quả: Số lượng bản ghi tài khoản đã bị vô hiệu hóa.
         */
        // Vo hieu hoa tai khoan khi nhan vien nghi viec
        // Dong thoi tang tokenVersion de thu hoi JWT cu
        @Modifying(clearAutomatically = true, flushAutomatically = true)
        @Query("""
                        update Account a
                           set a.active = false,
                               a.tokenVersion = coalesce(a.tokenVersion, 0) + 1,
                               a.updatedAt = CURRENT_TIMESTAMP
                         where a.employeeId = :employeeId
                        """)
        int deactivateAndRevokeByEmployeeId(
                        @Param("employeeId") Long employeeId);

        /**
         * Chức năng: Tăng tokenVersion để thu hồi các JWT hiện tại của tài khoản (giữ lại để tương thích cũ).
         * Đầu vào: {@code @Modifying} cập nhật trực tiếp cột {@code tokenVersion} theo {@code accountId}.
         * Kết quả: Số bản ghi được cập nhật.
         */
        // Vo hieu hoa cac JWT hien tai khi dang xuat
        // Compatibility only: AuthService.logout now locks and updates the versioned entity.
        @Deprecated(forRemoval = false)
        @Modifying(clearAutomatically = true, flushAutomatically = true)
        @Query("""
                        update Account a
                           set a.tokenVersion = a.tokenVersion + 1,
                               a.updatedAt = CURRENT_TIMESTAMP
                         where a.accountId = :accountId
                        """)
        int incrementTokenVersion(
                        @Param("accountId") Long accountId);

        /**
         * Chức năng: Cập nhật mật khẩu mới và tăng tokenVersion để thu hồi mọi JWT cũ khi đổi mật khẩu.
         * Đầu vào: {@code @Modifying} chỉ áp dụng cho tài khoản đang hoạt động ({@code active = true}) theo {@code accountId} và {@code passwordHash}.
         * Kết quả: Số bản ghi được cập nhật (1 nếu thành công, 0 nếu tài khoản không tồn tại hoặc đã bị khóa).
         */
        // Cap nhat mat khau va thu hoi JWT cu
        @Modifying(clearAutomatically = true, flushAutomatically = true)
        @Query("""
                        update Account a
                           set a.passwordHash = :passwordHash,
                               a.tokenVersion = a.tokenVersion + 1,
                               a.updatedAt = CURRENT_TIMESTAMP
                         where a.accountId = :accountId
                           and a.active = true
                        """)
        int updatePasswordAndIncrementTokenVersion(
                        @Param("accountId") Long accountId,
                        @Param("passwordHash") String passwordHash);
}
