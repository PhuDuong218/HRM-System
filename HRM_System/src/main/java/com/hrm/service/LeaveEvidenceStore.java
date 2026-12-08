package com.hrm.service;
import java.nio.file.*;import java.io.*;import java.util.*;
import org.springframework.beans.factory.annotation.Value;import org.springframework.stereotype.Service;
/**
 * Service quản lý lưu trữ và đọc tệp minh chứng xin nghỉ phép (ảnh JPG, PNG hoặc tài liệu PDF) trên hệ thống tệp cục bộ.
 * Annotation @Service đăng ký bean nghiệp vụ; xác thực dung lượng tối đa 3 MB, kiểm tra magic bytes thực tế của file
 * và áp dụng regex đường dẫn nghiêm ngặt để phòng chống lỗ hổng Path Traversal.
 */
@Service public class LeaveEvidenceStore {
 private final Path root;
 /**
  * Khởi tạo kho lưu trữ với thư mục gốc lấy từ cấu hình {@code hrm.leave.evidence-directory} (mặc định {@code ~/.hrm/leave-evidence}).
  */
 public LeaveEvidenceStore(@Value("${hrm.leave.evidence-directory:${user.home}/.hrm/leave-evidence}") String directory){root=Path.of(directory).toAbsolutePath().normalize();}
 /** Record hứng chuỗi nội dung Base64 của tệp minh chứng gửi lên. */
 public record Upload(String content){}
 /** Record trả về đường dẫn tham chiếu {@code reference}, nội dung Base64 {@code content} và MIME {@code contentType}. */
 public record FileData(String reference,String content,String contentType){}
 /**
  * Chức năng: Giải mã chuỗi Base64, kiểm tra dung lượng/định dạng và lưu tệp minh chứng vào thư mục riêng của nhân viên.
  * Đầu vào: Mã nhân viên sở hữu {@code owner} và chuỗi Base64 {@code encoded}.
  * Xử lý & Kết quả: Giới hạn kích thước tối đa 3 MB, kiểm tra magic bytes qua {@code extension(data)},
  * tạo đường dẫn {@code owner/<uuid>.<ext>} và ghi mới bằng {@code Files.write(..., CREATE_NEW)}, trả về {@code FileData}.
  */
 public FileData upload(long owner,String encoded){
  if(encoded==null||encoded.length()>4200000)throw PersonnelWorkflowSupport.bad("Minh chứng tối đa 3 MB");
  byte[] data;try{data=Base64.getDecoder().decode(encoded);}catch(IllegalArgumentException e){throw PersonnelWorkflowSupport.bad("Tệp minh chứng không hợp lệ");}
  if(data.length==0||data.length>3*1024*1024)throw PersonnelWorkflowSupport.bad("Minh chứng tối đa 3 MB");
  String ext=extension(data);String ref=owner+"/"+UUID.randomUUID()+ext;
  try{Path file=root.resolve(ref);Files.createDirectories(file.getParent());Files.write(file,data,StandardOpenOption.CREATE_NEW);}catch(IOException e){throw new IllegalStateException("Không lưu được minh chứng",e);}
  return new FileData(ref,null,type(ext));
 }
 /**
  * Chức năng: Nhận diện định dạng tệp thực tế dựa trên các byte chữ ký đầu tệp (magic bytes).
  * Đầu vào: Mảng byte nội dung tệp {@code d}.
  * Xử lý & Kết quả: Trả về {@code .pdf}, {@code .jpg} hoặc {@code .png}; ném lỗi BAD_REQUEST nếu sai định dạng cho phép.
  */
 private String extension(byte[] d){if(d.length>4&&d[0]=='%'&&d[1]=='P'&&d[2]=='D'&&d[3]=='F')return ".pdf";if(d.length>3&&(d[0]&255)==255&&(d[1]&255)==216&&(d[2]&255)==255)return ".jpg";if(d.length>=8&&java.util.Arrays.equals(java.util.Arrays.copyOf(d,8),new byte[]{(byte)137,80,78,71,13,10,26,10}))return ".png";throw PersonnelWorkflowSupport.bad("Chỉ chấp nhận ảnh JPG, PNG hoặc PDF");}
 /**
  * Chức năng: Kiểm tra định dạng chuỗi tham chiếu minh chứng và chuẩn hóa đường dẫn vật lý trên đĩa.
  * Đầu vào: Chuỗi tham chiếu {@code ref} theo mẫu {@code <ownerId>/<uuid>.(pdf|jpg|png)}.
  * Xử lý & Kết quả: Chặn đường dẫn không khớp regex để chống Path Traversal; trả về {@code Path} đã chuẩn hóa.
  */
 private Path path(String ref){if(ref==null||!ref.matches("[1-9][0-9]*/[a-f0-9-]{36}\\.(pdf|jpg|png)"))throw PersonnelWorkflowSupport.bad("Minh chứng không hợp lệ");return root.resolve(ref).normalize();}
 /**
  * Chức năng: Xác thực tệp minh chứng tồn tại trên đĩa và thuộc quyền sở hữu của đúng nhân viên {@code owner}.
  * Đầu vào: Mã nhân viên {@code owner} và tham chiếu tệp {@code ref}.
  * Xử lý & Kết quả: Ném BAD_REQUEST nếu {@code ref} không bắt đầu bằng {@code owner/} hoặc tệp không tồn tại.
  */
 public void requireOwned(long owner,String ref){if(ref==null||!ref.startsWith(owner+"/")||!Files.isRegularFile(path(ref)))throw PersonnelWorkflowSupport.bad("Cần đính kèm minh chứng hợp lệ của bạn");}
 /**
  * Chức năng: Đọc tệp minh chứng từ đĩa và mã hóa sang Base64 kèm MIME type để trả về cho giao diện xem/tải.
  * Đầu vào: Chuỗi tham chiếu {@code ref}.
  * Xử lý & Kết quả: Đọc toàn bộ byte từ {@code path(ref)}, mã hóa Base64 và trả về {@code FileData}; ném lỗi CONFLICT nếu không đọc được tệp.
  */
 public FileData read(String ref){try{byte[] d=Files.readAllBytes(path(ref));return new FileData(ref,Base64.getEncoder().encodeToString(d),type(extension(d)));}catch(IOException e){throw PersonnelWorkflowSupport.conflict("Không tìm thấy tệp minh chứng");}}
 /**
  * Chức năng: Ánh xạ phần mở rộng tệp sang chuỗi MIME type tương ứng ({@code application/pdf}, {@code image/png}, {@code image/jpeg}).
  */
 private String type(String ext){return switch(ext){case ".pdf"->"application/pdf";case ".png"->"image/png";default->"image/jpeg";};}
}
