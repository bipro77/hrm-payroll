package com.hrm.payroll.service;

import com.hrm.payroll.dto.*;
import jakarta.servlet.http.HttpServletResponse;

public interface AuthService {

    AuthResponse login(AuthRequest request, HttpServletResponse response);

    RefreshResponse refresh(String rawRefreshToken, HttpServletResponse response);

    LogoutResponse logout(String rawRefreshToken, String accessToken, HttpServletResponse response);

    RegisterResponse register(RegisterRequest request);

    ChangePasswordResponse changePassword(String username, ChangePasswordRequest request, String accessToken);
}
