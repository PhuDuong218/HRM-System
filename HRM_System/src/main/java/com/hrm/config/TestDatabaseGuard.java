package com.hrm.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;

/**
 * Lớp bảo vệ cơ sở dữ liệu khi chạy ứng dụng hoặc kiểm thử với profile "hrm-test".
 * - @Configuration: khai báo cấu hình Spring.
 * - @Profile("hrm-test"): chỉ kích hoạt bean bảo vệ khi hệ thống chạy đúng profile kiểm thử, ngăn việc kết nối nhầm vào DB thật.
 */
/** Fail before repositories/jobs are created if the explicit test profile targets real data. */
@Configuration
@Profile("hrm-test")
public class TestDatabaseGuard {
    /**
     * Chức năng: Đăng ký BeanFactoryPostProcessor kiểm tra URL kết nối DB trước khi khởi tạo Repository hoặc Job.
     * Đầu vào / Annotation: @Bean; Environment để đọc thuộc tính spring.datasource.url.
     * Xử lý & Kết quả: Phân tích tên database trong chuỗi JDBC SQL Server và ném lỗi nếu không trỏ đúng database "hrm_test".
     */
    @Bean
    static BeanFactoryPostProcessor requireTestDatabase(Environment environment) {
        return factory -> {
            String url=environment.getProperty("spring.datasource.url","");
            // Trích xuất tham số databaseName hoặc database từ chuỗi kết nối JDBC
            var target=java.util.regex.Pattern.compile("(?i);(?:databaseName|database)=([^;]*)").matcher(url);
            int targets=0;boolean correct=false;
            while(target.find()){targets++;correct="hrm_test".equalsIgnoreCase(target.group(1));}
            // Chặn khởi động ngay nếu URL không phải SQL Server hoặc không chỉ định duy nhất database hrm_test
            if(!url.startsWith("jdbc:sqlserver:")||targets!=1||!correct)
                throw new IllegalStateException("Profile hrm-test chỉ được kết nối databaseName=hrm_test");
        };
    }
}
