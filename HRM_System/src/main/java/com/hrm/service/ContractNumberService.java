package com.hrm.service;
import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.stereotype.Service;
/**
 * Service cấp phát số hợp đồng duy nhất dựa trên sequence trong cơ sở dữ liệu.
 * {@code @Service}: Đăng ký bean tầng nghiệp vụ trong Spring.
 */
@Service public class ContractNumberService {
 private final JdbcTemplate db;
 /**
  * Chức năng: Khởi tạo service với {@code JdbcTemplate} để truy vấn sequence cấp số hợp đồng.
  */
 public ContractNumberService(JdbcTemplate db){this.db=db;}
 /**
  * Chức năng: Lấy giá trị kế tiếp từ {@code dbo.contract_number_sequence} và tạo mã số hợp đồng chuẩn hóa.
  * Đầu vào: {@code typeCode} (mã loại hợp đồng dùng làm tiền tố).
  * Xử lý & Kết quả: Truy vấn sequence trên SQL Server, kiểm tra khác {@code null} và gọi
  * {@link ContractGeneratedFields#number(String, long)} để trả về chuỗi số hợp đồng.
  */
 public String next(String typeCode){Long number=db.queryForObject("SELECT NEXT VALUE FOR dbo.contract_number_sequence",Long.class);if(number==null)throw new IllegalStateException("No contract number allocated");return ContractGeneratedFields.number(typeCode,number);}
}
