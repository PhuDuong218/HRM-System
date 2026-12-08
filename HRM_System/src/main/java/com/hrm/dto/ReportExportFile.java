package com.hrm.dto;

/**
 * DTO (Java Record) đóng gói tệp báo cáo xuất ra (Excel/PDF/CSV) để Controller trả về cho người dùng tải xuống.
 * Gồm tên tệp gợi ý (fileName) và dữ liệu nhị phân của tệp (content).
 */
public record ReportExportFile(String fileName, byte[] content) {
}
