package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.PayrollResponse;
import com.hrm.payroll.enums.PayrollStatus;
import com.hrm.payroll.service.PayslipPdfService;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Image;
import org.openpdf.text.PageSize;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfTemplate;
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

    // The same colours as the web app (frontend/src/theme.css).
    private static final Color INDIGO = new Color(0x4B49B8);
    private static final Color INDIGO_TINT = new Color(0xECEBFB);
    private static final Color TEAL = new Color(0x3FD6C4);
    private static final Color INK = new Color(0x1B1A3A);
    private static final Color GREY = new Color(0x6B6A86);
    private static final Color LINE = new Color(0xE4E4EE);

    private static final Font BRAND = new Font(Font.HELVETICA, 20, Font.BOLD, INK);
    private static final Font PERIOD = new Font(Font.HELVETICA, 14, Font.BOLD, INK);
    private static final Font MUTED = new Font(Font.HELVETICA, 9, Font.NORMAL, GREY);
    private static final Font HEADING = new Font(Font.HELVETICA, 10, Font.BOLD, INDIGO);
    private static final Font BODY = new Font(Font.HELVETICA, 10, Font.NORMAL, INK);
    private static final Font BOLD = new Font(Font.HELVETICA, 10, Font.BOLD, INK);
    private static final Font NET_LABEL = new Font(Font.HELVETICA, 13, Font.BOLD, Color.WHITE);
    private static final Font NET_AMOUNT = new Font(Font.HELVETICA, 18, Font.BOLD, Color.WHITE);
    private static final Font WATERMARK =
            new Font(Font.HELVETICA, 130, Font.BOLD, new Color(225, 225, 235));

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

            document.add(header(writer, payslip));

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

            document.add(netPay(money(payslip.getNetSalary())));
        }
        return bytes.toByteArray();
    }

    /** Logo and product name on the left, pay period and status on the right. */
    private static PdfPTable header(PdfWriter writer, PayrollResponse payslip) {
        PdfPTable header = new PdfPTable(new float[]{34, 250, 215});
        header.setWidthPercentage(100);

        Image logo = logo(writer);
        logo.scaleToFit(26, 31);
        header.addCell(headerCell(new PdfPCell(logo, false)));

        PdfPCell brand = headerCell(new PdfPCell(new Phrase("PayCore", BRAND)));
        brand.setPaddingLeft(6);
        header.addCell(brand);

        PdfPCell period = headerCell(new PdfPCell());
        String status = payslip.getStatus().name();
        period.addElement(aligned("Payslip for " + period(payslip), PERIOD));
        period.addElement(aligned("Status: " + status.charAt(0) + status.substring(1).toLowerCase(Locale.ROOT), MUTED));
        header.addCell(period);
        return header;
    }

    private static org.openpdf.text.Paragraph aligned(String text, Font font) {
        org.openpdf.text.Paragraph paragraph = new org.openpdf.text.Paragraph(text, font);
        paragraph.setAlignment(Element.ALIGN_RIGHT);
        return paragraph;
    }

    private static PdfPCell headerCell(PdfPCell cell) {
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(INDIGO);
        cell.setBorderWidth(2);
        cell.setPadding(0);
        cell.setPaddingBottom(12);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return cell;
    }

    /**
     * The shield mark as vector shapes, so it stays sharp when printed. Same outline as
     * frontend/public/favicon.svg; PDF counts y from the bottom, hence the mirrored values.
     */
    private static Image logo(PdfWriter writer) {
        PdfTemplate mark = writer.getDirectContent().createTemplate(72, 86);

        mark.setColorFill(INDIGO);
        mark.moveTo(36, 86);
        mark.lineTo(72, 74);
        mark.lineTo(72, 46);
        mark.curveTo(72, 24, 57, 9, 36, 0);
        mark.curveTo(15, 9, 0, 24, 0, 46);
        mark.lineTo(0, 74);
        mark.closePath();
        mark.fill();

        mark.setColorStroke(Color.WHITE);
        mark.setLineWidth(9);
        mark.setLineCap(PdfContentByte.LINE_CAP_ROUND);
        mark.setLineJoin(PdfContentByte.LINE_JOIN_ROUND);
        mark.moveTo(27, 22);
        mark.lineTo(27, 62);
        mark.lineTo(40, 62);
        mark.curveTo(46.1f, 62, 51, 57.1f, 51, 51);
        mark.curveTo(51, 44.9f, 46.1f, 40, 40, 40);
        mark.lineTo(29, 40);
        mark.stroke();

        mark.setColorFill(TEAL);
        mark.circle(40, 51, 3.5f);
        mark.fill();

        return Image.getInstance(mark);
    }

    private static PdfPTable table(String heading) {
        PdfPTable table = new PdfPTable(new float[]{3, 2});
        table.setWidthPercentage(100);
        table.setSpacingBefore(14);
        PdfPCell title = cell(heading, HEADING, Element.ALIGN_LEFT);
        title.setColspan(2);
        title.setBorder(Rectangle.NO_BORDER);
        title.setBackgroundColor(INDIGO_TINT);
        table.addCell(title);
        return table;
    }

    private static PdfPTable netPay(String amount) {
        PdfPTable table = new PdfPTable(new float[]{3, 2});
        table.setWidthPercentage(100);
        table.setSpacingBefore(18);
        table.addCell(netCell("Net pay", NET_LABEL, Element.ALIGN_LEFT));
        table.addCell(netCell(amount, NET_AMOUNT, Element.ALIGN_RIGHT));
        return table;
    }

    private static PdfPCell netCell(String text, Font font, int alignment) {
        PdfPCell cell = cell(text, font, alignment);
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setBackgroundColor(INDIGO);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(10);
        cell.setPaddingBottom(14);
        return cell;
    }

    private static void row(PdfPTable table, String label, String value, Font font) {
        table.addCell(cell(label, font, Element.ALIGN_LEFT));
        table.addCell(cell(value == null || value.isBlank() ? "-" : value, font, Element.ALIGN_RIGHT));
    }

    /** A cell with only a thin line under it. */
    private static PdfPCell cell(String text, Font font, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setPadding(5);
        cell.setPaddingBottom(7);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(LINE);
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
