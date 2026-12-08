
package com.hrm.config;

import javax.sql.DataSource;

import jakarta.persistence.EntityManagerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.orm.jpa.JpaTransactionManager;

/**
 * Cấu hình các bộ quản lý giao dịch (Transaction Manager) tách riêng cho JPA và JDBC thuần.
 * Annotation @Configuration khai báo các bean TransactionManager cho toàn hệ thống.
 */
@Configuration
public class JdbcTransactionConfig {

    /**
     * Chức năng: Cung cấp JpaTransactionManager làm bộ quản lý giao dịch mặc định cho các thao tác JPA/Hibernate.
     * Đầu vào / Annotation: EntityManagerFactory; @Bean("transactionManager") và @Primary chọn làm mặc định.
     * Xử lý & Kết quả: Khởi tạo và trả về JpaTransactionManager dùng chung với @Transactional.
     */
    @Bean("transactionManager")
    @Primary
    public JpaTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }

    /**
     * Chức năng: Cung cấp JdbcTransactionManager riêng cho phân hệ xếp lịch ca làm việc sử dụng JDBC/JdbcTemplate.
     * Đầu vào / Annotation: DataSource kết nối CSDL; @Bean("scheduleTransactionManager") định danh riêng.
     * Xử lý & Kết quả: Trả về JdbcTransactionManager giúp tách biệt giao dịch JDBC với tầng JPA.
     */
    @Bean("scheduleTransactionManager")
    public JdbcTransactionManager scheduleTransactionManager(
            DataSource dataSource) {

        return new JdbcTransactionManager(dataSource);
    }
}
