package com.hrm.payroll.service;

import com.hrm.payroll.dto.AuthRequest;
import com.hrm.payroll.dto.AuthResponse;
import com.hrm.payroll.dto.RegisterRequest;
import com.hrm.payroll.dto.RegisterResponse;

public interface AuthService {

    AuthResponse login(AuthRequest request);

    RegisterResponse register(RegisterRequest request);
}
