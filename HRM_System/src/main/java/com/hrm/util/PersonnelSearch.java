package com.hrm.util;
import java.text.Normalizer;
import java.util.*;
import org.springframework.data.domain.*;
/**
 * Lớp tiện ích hỗ trợ tìm kiếm nhân sự tiếng Việt không dấu (chuẩn hóa dấu thanh, chữ đ/Đ) và phân trang trên danh sách trong bộ nhớ.
 */
public final class PersonnelSearch {
 /** Ngăn khởi tạo thể hiện bên ngoài vì đây là lớp tiện ích tĩnh. */
 private PersonnelSearch(){}
 /**
  * Chức năng: Chuẩn hóa chuỗi văn bản tiếng Việt phục vụ so khớp tìm kiếm không phân biệt hoa/thường và dấu.
  * Đầu vào: text là chuỗi cần chuẩn hóa (an toàn với giá trị null).
  * Xử lý & Kết quả: Tách dấu Unicode dạng NFD, xóa toàn bộ dấu thanh, quy đổi đ/Đ thành d, chuyển chữ thường và cắt khoảng trắng thừa.
  */
 public static String normalize(String text){return Normalizer.normalize(Objects.toString(text,""),Normalizer.Form.NFD).replaceAll("\\p{M}+", "").replace('đ','d').replace('Đ','D').toLowerCase(Locale.ROOT).trim();}
 /**
  * Chức năng: Kiểm tra từ khóa tìm kiếm có khớp đồng thời trên tập hợp các trường thông tin của nhân viên hay không.
  * Đầu vào: keyword (từ khóa người dùng nhập) và fields (các trường thông tin như mã NV, họ tên, email, phòng ban...).
  * Xử lý & Kết quả: Nối và chuẩn hóa các trường, tách từ khóa theo khoảng trắng/gạch nối rồi kiểm tra tất cả các từ đều xuất hiện (allMatch); trả về true nếu khớp.
  */
 public static boolean matches(String keyword,Object... fields){String text=normalize(Arrays.stream(fields).map(x->Objects.toString(x,"")).collect(java.util.stream.Collectors.joining(" ")));return Arrays.stream(normalize(keyword).replaceAll("[—–]", " ").replaceAll("(?<!\\S)-(?!\\S)", " ").trim().split("\\s+")).allMatch(text::contains);}
 /**
  * Chức năng: Phân trang thủ công một danh sách kết quả đã lọc trong bộ nhớ thành đối tượng Page<T> chuẩn Spring Data.
  * Đầu vào: rows (danh sách kết quả), page (chỉ số trang từ 0), size (số phần tử mỗi trang).
  * Xử lý & Kết quả: Gọi PagingUtils.create kiểm tra tham số phân trang, cắt subList an toàn theo offset và trả về PageImpl.
  */
 public static <T> Page<T> page(List<T> rows,int page,int size){var paging=PagingUtils.create(page,size,Sort.unsorted());long offset=paging.getOffset();int from=(int)Math.min(offset,rows.size());return new PageImpl<>(rows.subList(from,Math.min(from+size,rows.size())),paging,rows.size());}
}
