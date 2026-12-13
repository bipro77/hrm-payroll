package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.PayrollResponse;
import com.hrm.payroll.enums.PayrollStatus;
import com.hrm.payroll.service.PayslipPdfService;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.Locale;

@Service
public class PayslipPdfServiceImpl implements PayslipPdfService {

    private static final Font TITLE = new Font(Font.HELVETICA, 18, Font.BOLD);
    private static final Font HEADING = new Font(Font.HELVETICA, 11, Font.BOLD);
    private static final Font BODY = new Font(Font.HELVETICA, 10, Font.NORMAL);
    private static final Font BOLD = new Font(Font.HELVETICA, 10, Font.BOLD);
    private static final Font WATERMARK =
            new Font(Font.HELVETICA, 130, Font.BOLD, new Color(225, 225, 225));

    @Override
    public byte[] render(PayrollResponse payslip) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (Document document = new Document(PageSize.A4, 48, 48, 48, 48)) {
            PdfWriter writer = PdfWriter.getInstance(document, bytes);
            document.addTitle("Payslip " + period(payslip));
            document.open();

            if (payslip.getStatus() == PayrollStatus.DRAFT) {
                // Drawn under the text so the figures stay readable.
                ColumnText.showTextAligned(writer.getDirectContentUnder(), Element.ALIGN_CENTER,
                        new Phrase("DRAFT", WATERMARK),
                        PageSize.A4.getWidth() / 2, PageSize.A4.getHeight() / 2, 45);
            }

            document.add(new Paragraph("PayCore - Payslip", TITLE));
            document.add(new Paragraph(period(payslip) + "    Status: " + payslip.getStatus(), BODY));

            PdfPTable employee = table("Employee");
            row(employee, "Name", payslip.getEmployeeName(), BODY);
            row(employee, "Designation", payslip.getEmployeeDesignation(), BODY);
            row(employee, "Department", payslip.getEmployeeDepartment(), BODY);
            row(employee, "Email", payslip.getEmployeeEmail(), BODY);
            document.add(employee);

            PdfPTable attendance = table("Attendance");
            row(attendance, "Working days", text(payslip.getWorkingDays()), BODY);
            row(attendance, "Present days", text(payslip.getPresentDays()), BODY);
            row(attendance, "Unpaid leave days", text(payslip.getUnpaidLeaveDays()), BODY);
            row(attendance, "Absent days", text(payslip.getAbsentDays()), BODY);
            document.add(attendance);

            PdfPTable earnings = table("Earnings");
            row(earnings, "Basic salary", money(payslip.getBasicSalary()), BODY);
            row(earnings, "House rent allowance", money(payslip.getHra()), BODY);
            row(earnings, "Transport allowance", money(payslip.getTransportAllowance()), BODY);
            row(earnings, "Medical allowance", money(payslip.getMedicalAllowance()), BODY);
            row(earnings, "Gross salary", money(payslip.getGrossSalary()), BOLD);
            document.add(earnings);

            PdfPTable deductions = table("Deductions");
            row(deductions, "Provident fund", money(payslip.getPfDeduction()), BODY);
            row(deductions, "Professional tax", money(payslip.getProfessionalTax()), BODY);
            row(deductions, "Income tax", money(payslip.getIncomeTax()), BODY);
            row(deductions, "Unpaid leave", money(payslip.getUnpaidLeaveDeduction()), BODY);
            row(deductions, "Absent days", money(payslip.getAbsentDeduction()), BODY);
            row(deductions, "Total deductions", money(payslip.getTotalDeductions()), BOLD);
            document.add(deductions);

            PdfPTable net = table("Summary");
            row(net, "Net pay", money(payslip.getNetSalary()), HEADING);
            document.add(net);
        }
        return bytes.toByteArray();
    }

    private static PdfPTable table(String heading) {
        PdfPTable table = new PdfPTable(new float[]{3, 2});
        table.setWidthPercentage(100);
        table.setSpacingBefore(14);
        PdfPCell title = new PdfPCell(new Phrase(heading, HEADING));
        title.setColspan(2);
        title.setPadding(6);
        title.setBackgroundColor(new Color(240, 240, 240));
        table.addCell(title);
        return table;
    }

    private static void row(PdfPTable table, String label, String value, Font font) {
        table.addCell(cell(label, font, Element.ALIGN_LEFT));
        table.addCell(cell(value == null || value.isBlank() ? "-" : value, font, Element.ALIGN_RIGHT));
    }

    private static PdfPCell cell(String text, Font font, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setPadding(5);
        cell.setHorizontalAlignment(alignment);
        return cell;
    }

    private static String period(PayrollResponse payslip) {
        return Month.of(payslip.getMonth()).getDisplayName(TextStyle.FULL, Locale.US)
                + " " + payslip.getYear();
    }

    private static String money(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.US)
                .format(amount == null ? BigDecimal.ZERO : amount);
    }

    private static String text(Object value) {
        return value == null ? "0" : value.toString();
    }
}
