package com.hrm.config;

import java.time.Clock;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

/** @Past/@Future use the same business clock as date-sensitive services. */
/**
 * Cấu hình Bean Validation sử dụng chung đồng hồ nghiệp vụ HRM khi kiểm tra ngày quá khứ/tương lai.
 * Annotation @Configuration đánh dấu lớp cấu hình bộ kiểm tra dữ liệu đầu vào (Validator).
 */
@Configuration
public class BusinessValidationConfiguration {
    /**
     * Chức năng: Tạo LocalValidatorFactoryBean dùng hrmBusinessClock cho các annotation @Past, @Future.
     * Đầu vào / Annotation: @Bean; @Qualifier("hrmBusinessClock") tiêm đúng bean đồng hồ múi giờ Việt Nam.
     * Xử lý & Kết quả: Gắn clockProvider vào cấu hình Hibernate Validator và trả về bean validator.
     */
    @Bean
    public LocalValidatorFactoryBean validator(@Qualifier("hrmBusinessClock") Clock clock) {
        var validator=new LocalValidatorFactoryBean();
        validator.setConfigurationInitializer(configuration -> configuration.clockProvider(() -> clock));
        return validator;
    }
}
