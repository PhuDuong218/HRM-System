package com.hrm.dto;

import java.time.LocalDate;

/**
 * DTO (Java record) trả về thông tin tài khoản và hồ sơ nhân viên của người dùng đang đăng nhập.
 *
 * @param username         Tên đăng nhập hệ thống
 * @param role             Vai trò phân quyền của tài khoản (ADMIN, HR, MANAGER, EMPLOYEE...)
 * @param employeeCode     Mã nhân viên
 * @param fullName         Họ và tên đầy đủ của nhân viên
 * @param birthDate        Ngày sinh
 * @param email            Địa chỉ email liên hệ
 * @param phone            Số điện thoại liên hệ
 * @param address          Địa chỉ cư trú
 * @param identityNumber   Số CCCD/CMND
 * @param hireDate         Ngày vào làm chính thức
 * @param employmentStatus Trạng thái lao động hiện tại (đang làm việc, nghỉ việc...)
 * @param departmentName   Tên phòng ban đang công tác
 * @param positionName     Tên chức vụ/vị trí công việc hiện tại
 */
public record CurrentUserResponse(
        String username, String role, String employeeCode, String fullName,
        LocalDate birthDate, String email, String phone, String address, String identityNumber,
        LocalDate hireDate, String employmentStatus, String departmentName, String positionName) {
}
