package com.hrm.controller;

import com.hrm.dto.EmployeeContactPatchDTO;
import com.hrm.dto.CurrentUserResponse;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.AuthService;
import com.hrm.service.EmployeeContactService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/**
 * Controller cho phép nhân viên hiện tại xem và tự cập nhật hồ sơ cá nhân tại đường dẫn gốc {@code /api/me/profile}.
 * Dùng {@code @RestController} và {@code @RequestMapping("/api/me/profile")} cho tính năng self-service của nhân viên.
 */
@RestController
@RequestMapping("/api/me/profile")
public class MyProfileController {
    private final EmployeeContactService contacts;
    private final AuthService auth;
    private final com.hrm.service.EmployeeService employees;
    /**
     * Khởi tạo controller và tiêm các service quản lý liên hệ cá nhân, xác thực tài khoản và hồ sơ nhân viên.
     */
    public MyProfileController(EmployeeContactService contacts, AuthService auth, com.hrm.service.EmployeeService employees) {
        this.contacts = contacts;
        this.auth = auth;
        this.employees = employees;
    }
    /**
     * Chức năng: Lấy thông tin chi tiết hồ sơ cá nhân của nhân viên đang đăng nhập (GET {@code /api/me/profile}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount actor}.
     * Xử lý & Kết quả: Xác nhận phiên đăng nhập qua {@code auth.currentUser(actor)} rồi gọi {@code employees.getEmployeeDetailById(actor.employeeId())}, trả về {@code EmployeeDetailDTO}.
     */
    @GetMapping
    public com.hrm.dto.EmployeeDetailDTO get(@AuthenticationPrincipal AuthenticatedAccount actor) {
        auth.currentUser(actor);
        return employees.getEmployeeDetailById(actor.employeeId());
    }

    /**
     * Chức năng: Cập nhật thông tin liên hệ cá nhân của nhân viên hiện tại (PUT {@code /api/me/profile}), bọc trong {@code @Transactional} để đảm bảo toàn vẹn dữ liệu.
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount actor} và {@code @Valid @RequestBody EmployeeContactPatchDTO request}.
     * Xử lý & Kết quả: Kiểm tra tài khoản qua {@code auth.currentUser(actor)}, cập nhật thông tin qua {@code contacts.updateOwnContact(actor, request)}, rồi trả về {@code CurrentUserResponse} mới nhất.
     */
    @PutMapping
    @Transactional
    public CurrentUserResponse update(@AuthenticationPrincipal AuthenticatedAccount actor,
                                      @Valid @RequestBody EmployeeContactPatchDTO request) {
        auth.currentUser(actor);
        contacts.updateOwnContact(actor, request);
        return auth.currentUser(actor);
    }
}
