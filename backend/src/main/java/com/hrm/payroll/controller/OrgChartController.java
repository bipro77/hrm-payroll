package com.hrm.payroll.controller;

import com.hrm.payroll.dto.OrgNode;
import com.hrm.payroll.service.OrgChartService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Open to every signed-in user: it shows names and job titles only. */
@RestController
@RequestMapping("/api/org-chart")
@RequiredArgsConstructor
public class OrgChartController {

    private final OrgChartService orgChart;

    @GetMapping
    public List<OrgNode> get() {
        return orgChart.getChart();
    }
}
