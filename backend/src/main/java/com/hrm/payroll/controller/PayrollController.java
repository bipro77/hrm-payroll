package com.hrm.payroll.controller;

import com.hrm.payroll.service.PayrollReviewService;
import com.hrm.payroll.service.PayrollReviewSummaryService;
import com.hrm.payroll.dto.*;
import com.hrm.payroll.service.PayrollService;
import com.hrm.payroll.service.PayslipExplanationService;
import com.hrm.payroll.service.PayslipPdfService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/payroll")
@RequiredArgsConstructor
public class PayrollController {

    private final PayrollService payrollService;
    private final PayslipPdfService payslipPdfService;
    private final PayslipExplanationService payslipExplanationService;
    private final PayrollReviewService payrollReviewService;
    private final PayrollReviewSummaryService payrollReviewSummaryService;

    // =========================================================================
    // GENERATE — SINGLE
    // =========================================================================

    /**
     * Generates a payroll record for one employee for the given month/year.
     *
     * Why HR_MANAGER+: only authorised HR staff should trigger salary computation.
     * The generatorUsername is pulled from the JWT so it cannot be spoofed by the client.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/generate")
    public ResponseEntity<PayrollResponse> generatePayroll(
            @Valid @RequestBody PayrollRequest request,
            Authentication authentication) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(payrollService.generatePayroll(request, authentication.getName()));
    }

    // =========================================================================
    // GENERATE — BULK
    // =========================================================================

    /**
     * Generates payroll for ALL employees for a given month/year in one call.
     *
     * Employees who already have a payroll for that period are silently skipped.
     * Returns only the newly created records so the caller can verify what was processed.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/generate/bulk")
    public ResponseEntity<List<PayrollResponse>> generateBulkPayroll(
            @Valid @RequestBody BulkPayrollRequest request,
            Authentication authentication) {

        List<PayrollResponse> generated =
                payrollService.generateBulkPayroll(request, authentication.getName());

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(generated);
    }

    // =========================================================================
    // READ — MY PAYROLLS (employee self-service)
    // =========================================================================

    /**
     * Returns the authenticated employee's own payslip history.
     *
     * Why available to EMPLOYEE role: employees must be able to view their own payslips.
     * The service layer enforces ownership by resolving the user's linked Employee profile.
     */
    @GetMapping("/my")
    public PagedResponse<PayrollSummaryResponse> getMyPayrolls(
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication) {

        Pageable pageable = PageRequest.of(page, size);
        Page<PayrollSummaryResponse> result =
                payrollService.getMyPayrolls(authentication.getName(), pageable);

        return PagedResponse.<PayrollSummaryResponse>builder()
                .content(result.getContent())
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .build();
    }

    // =========================================================================
    // READ — ALL PAYROLLS (HR+, with optional filters)
    // =========================================================================

    /**
     * Returns all payroll records with optional filters for month, year, and status.
     *
     * Passing no filter params returns all records (newest period first).
     * The service layer handles null params gracefully — no separate endpoints needed.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @GetMapping
    public PagedResponse<PayrollSummaryResponse> getAllPayrolls(
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false)    Integer month,
            @RequestParam(required = false)    Integer year,
            @RequestParam(required = false)    String status) {

        Pageable pageable = PageRequest.of(page, size);
        Page<PayrollSummaryResponse> result =
                payrollService.getAllPayrolls(month, year, status, pageable);

        return PagedResponse.<PayrollSummaryResponse>builder()
                .content(result.getContent())
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .build();
    }

    /** Drafts of a month that deserve a second look. A GET: it only reads, and it never blocks approval. */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @GetMapping("/review")
    public PayrollReviewResponse reviewDrafts(@RequestParam int month, @RequestParam int year) {
        return payrollReviewService.review(month, year);
    }

    /** The same review in a few sentences written by AI. */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @GetMapping("/review/summary")
    public PayrollReviewSummaryResponse summarizeDrafts(
            @RequestParam int month, @RequestParam int year, Authentication authentication) {
        return payrollReviewSummaryService.summarize(authentication.getName(), month, year);
    }

    // =========================================================================
    // READ — PAYROLLS BY EMPLOYEE
    // =========================================================================

    /**
     * Returns all payslips for a specific employee.
     *
     * Access rule (enforced in service):
     * - EMPLOYEE role: can only access their own employeeId.
     * - HR_MANAGER and above: can access any employee's records.
     */
    @GetMapping("/employee/{employeeId}")
    public PagedResponse<PayrollSummaryResponse> getPayrollsByEmployee(
            @PathVariable Long employeeId,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication) {

        Pageable pageable = PageRequest.of(page, size);
        Page<PayrollSummaryResponse> result =
                payrollService.getPayrollsByEmployee(employeeId, authentication.getName(), pageable);

        return PagedResponse.<PayrollSummaryResponse>builder()
                .content(result.getContent())
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .build();
    }

    // =========================================================================
    // READ — SINGLE PAYSLIP
    // =========================================================================

    /**
     * Returns the full payslip detail for one payroll record.
     *
     * Access rule (enforced in service):
     * - EMPLOYEE role: can only access their own payslips.
     * - HR_MANAGER and above: can access any payslip.
     */
    @GetMapping("/{id}")
    public ResponseEntity<PayrollResponse> getPayrollById(
            @PathVariable Long id,
            Authentication authentication) {

        return ResponseEntity.ok(
                payrollService.getPayrollById(id, authentication.getName()));
    }

    /**
     * The same payslip as a PDF. It is read through getPayrollById, so ownership, the DRAFT rule
     * and audit logging are exactly those of the screen.
     */
    @GetMapping(value = "/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadPayslip(
            @PathVariable Long id,
            Authentication authentication) {

        PayrollResponse payslip = payrollService.getPayrollById(id, authentication.getName());
        String filename = "payslip-%d-%02d-%d.pdf".formatted(
                payslip.getYear(), payslip.getMonth(), payslip.getEmployeeId());

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .body(payslipPdfService.render(payslip));
    }

    /**
     * The payslip in plain language. A GET, because it changes nothing and the read-only demo
     * accounts must be able to use it. Access rules are those of the payslip.
     */
    @GetMapping("/{id}/explanation")
    public ResponseEntity<PayslipExplanationResponse> explainPayslip(
            @PathVariable Long id,
            Authentication authentication) {

        return ResponseEntity.ok(
                payslipExplanationService.explain(id, authentication.getName()));
    }

    // =========================================================================
    // UPDATE STATUS
    // =========================================================================

    /**
     * Advances a payroll record's lifecycle status.
     *
     * Allowed transitions: DRAFT → FINALIZED → PAID (enforced in service).
     * HR must finalise before marking as paid to enforce a two-step review process.
     */
    @PreAuthorize("hasAnyRole('HR_MANAGER', 'ADMIN', 'SUPER_ADMIN')")
    @PatchMapping("/{id}/status")
    public ResponseEntity<PayrollResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody PayrollStatusUpdateRequest request,
            Authentication authentication) {

        return ResponseEntity.ok(
                payrollService.updateStatus(id, request, authentication.getName()));
    }

    // =========================================================================
    // DELETE
    // =========================================================================

    /**
     * Permanently deletes a payroll record.
     *
     * Why ADMIN+: deletion of financial records is a sensitive operation.
     * Why DRAFT only: FINALIZED and PAID payrolls are immutable audit records
     * that must not be erased.
     */
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletePayroll(@PathVariable Long id) {
        payrollService.deletePayroll(id);
        return ResponseEntity.noContent().build();
    }
}
