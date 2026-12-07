package com.hrm.dto;

import java.util.List;

/**
 * DTO (Record) dùng chung (Generic {@code <T>}) để chuẩn hóa dữ liệu trả về có phân trang cho tất cả API danh sách.
 * @param items Danh sách phần tử của trang hiện tại
 * @param page Chỉ số trang hiện tại (bắt đầu từ 0)
 * @param size Số lượng bản ghi tối đa trên mỗi trang
 * @param totalElements Tổng số bản ghi thỏa điều kiện truy vấn
 * @param totalPages Tổng số trang dữ liệu
 */
public record PageResponse<T>(
    List<T> items, int page, int size, long totalElements, int totalPages
) {}