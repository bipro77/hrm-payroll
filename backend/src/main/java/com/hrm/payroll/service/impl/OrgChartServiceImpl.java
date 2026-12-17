package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.OrgNode;
import com.hrm.payroll.repository.EmployeeRepository;
import com.hrm.payroll.service.OrgChartService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OrgChartServiceImpl implements OrgChartService {

    private final EmployeeRepository employees;

    @Override
    @Transactional(readOnly = true)
    public List<OrgNode> getChart() {
        return employees.findOrgNodes();
    }
}
