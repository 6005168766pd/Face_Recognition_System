//package com.college.frs.utils;
//
//import com.college.frs.model.AttendanceRecord;
//import com.itextpdf.text.*;
//import com.itextpdf.text.pdf.*;
//import org.apache.poi.ss.usermodel.*;
//import org.apache.poi.ss.usermodel.Font;
//import org.apache.poi.xssf.usermodel.XSSFWorkbook;
//import org.slf4j.Logger;
//import org.slf4j.LoggerFactory;
//
//import java.io.*;
//import java.time.format.DateTimeFormatter;
//import java.util.List;
//
///**
// * Exports attendance data to PDF and Excel formats.
// */
//public final class ExportUtils {
//
//    private static final Logger LOG = LoggerFactory.getLogger(ExportUtils.class);
//    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");
//    private static final DateTimeFormatter D  = DateTimeFormatter.ofPattern("dd-MM-yyyy");
//
//    private ExportUtils() {}
//
//    /** Exports attendance list to a PDF file. Returns true on success. */
//    public static boolean exportAttendanceToPDF(List<AttendanceRecord> records, String path) {
//        try {
//            Document doc = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
//            PdfWriter.getInstance(doc, new FileOutputStream(path));
//            doc.open();
//
//            com.itextpdf.text.Font titleFont =
//                FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, BaseColor.DARK_GRAY);
//            Paragraph title = new Paragraph("Attendance Report", titleFont);
//            title.setAlignment(Element.ALIGN_CENTER);
//            title.setSpacingAfter(20);
//            doc.add(title);
//
//            PdfPTable table = new PdfPTable(6);
//            table.setWidthPercentage(100);
//            table.setWidths(new float[]{0.5f, 2f, 1.5f, 1.5f, 1.5f, 1f});
//
//            for (String h : new String[]{"No.","Name","Department","Date","Check-in","Status"})
//                addPdfHeader(table, h);
//
//            int no = 1;
//            for (AttendanceRecord r : records) {
//                table.addCell(String.valueOf(no++));
//                table.addCell(nvl(r.getUserName()));
//                table.addCell(nvl(r.getDepartment()));
//                table.addCell(r.getDate()    != null ? r.getDate().format(D)    : "");
//                table.addCell(r.getCheckIn() != null ? r.getCheckIn().format(DT): "");
//                PdfPCell sc = new PdfPCell(new Phrase(nvl(r.getStatus())));
//                sc.setBackgroundColor("Present".equals(r.getStatus()) ? new BaseColor(39,174,96)
//                        : "Late".equals(r.getStatus()) ? new BaseColor(243,156,18)
//                        : new BaseColor(192,57,43));
//                sc.setHorizontalAlignment(Element.ALIGN_CENTER);
//                table.addCell(sc);
//            }
//            doc.add(table);
//            doc.close();
//            LOG.info("PDF exported to '{}'", path);
//            return true;
//        } catch (Exception e) {
//            LOG.error("PDF export failed", e);
//            return false;
//        }
//    }
//
//    private static void addPdfHeader(PdfPTable t, String text) {
//        com.itextpdf.text.Font f = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, BaseColor.WHITE);
//        PdfPCell c = new PdfPCell(new Phrase(text, f));
//        c.setBackgroundColor(new BaseColor(41,128,185));
//        c.setHorizontalAlignment(Element.ALIGN_CENTER);
//        c.setPadding(6);
//        t.addCell(c);
//    }
//
//    /** Exports attendance list to an Excel .xlsx file. Returns true on success. */
//    public static boolean exportAttendanceToExcel(List<AttendanceRecord> records, String path) {
//        try (Workbook wb = new XSSFWorkbook()) {
//            Sheet sheet = wb.createSheet("Attendance");
//            CellStyle hs = wb.createCellStyle();
//            Font hf = wb.createFont();
//            hf.setBold(true);
//            hf.setColor(IndexedColors.WHITE.getIndex());
//            hs.setFont(hf);
//            hs.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
//            hs.setFillPattern(FillPatternType.SOLID_FOREGROUND);
//            hs.setAlignment(HorizontalAlignment.CENTER);
//            hs.setBorderBottom(BorderStyle.THIN);
//
//            String[] cols = {"No.","Name","Department","Date","Check-in","Status","Confidence"};
//            Row hr = sheet.createRow(0);
//            for (int i = 0; i < cols.length; i++) { Cell c = hr.createCell(i); c.setCellValue(cols[i]); c.setCellStyle(hs); }
//
//            int rn = 1;
//            for (AttendanceRecord r : records) {
//                Row row = sheet.createRow(rn++);
//                row.createCell(0).setCellValue(rn - 1);
//                row.createCell(1).setCellValue(nvl(r.getUserName()));
//                row.createCell(2).setCellValue(nvl(r.getDepartment()));
//                row.createCell(3).setCellValue(r.getDate()    != null ? r.getDate().format(D)    : "");
//                row.createCell(4).setCellValue(r.getCheckIn() != null ? r.getCheckIn().format(DT): "");
//                row.createCell(5).setCellValue(nvl(r.getStatus()));
//                row.createCell(6).setCellValue(String.format("%.1f", r.getConfidence()));
//            }
//            for (int i = 0; i < cols.length; i++) sheet.autoSizeColumn(i);
//            try (FileOutputStream fos = new FileOutputStream(path)) { wb.write(fos); }
//            LOG.info("Excel exported to '{}'", path);
//            return true;
//        } catch (IOException e) {
//            LOG.error("Excel export failed", e);
//            return false;
//        }
//    }
//
//    private static String nvl(String s) { return s != null ? s : ""; }
//}

package com.college.frs.utils;

import com.college.frs.model.AttendanceRecord;
import com.itextpdf.text.*;
import com.itextpdf.text.pdf.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.*;
import javax.swing.table.TableModel;
import java.io.*;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Exports attendance data to PDF and Excel formats.
 *
 * FIX v5.1 — added JTable-based overloads used by AdminDashboard:
 *   exportToPdf(JTable, path, title)
 *   exportToExcel(JTable, path, sheetName)
 */
public final class ExportUtils {

    private static final Logger LOG = LoggerFactory.getLogger(ExportUtils.class);
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");
    private static final DateTimeFormatter D  = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private ExportUtils() {}

    // ── JTable-based exports (used by AdminDashboard, HODDashboard, FacultyDashboard) ──

    /**
     * Exports the contents of a JTable to a PDF file.
     * Column headers are taken from the table model.
     */
    public static boolean exportToPdf(JTable table, String path, String title) {
        try {
            TableModel model = table.getModel();
            Document doc = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
            PdfWriter.getInstance(doc, new FileOutputStream(path));
            doc.open();

            com.itextpdf.text.Font titleFont =
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, BaseColor.DARK_GRAY);
            Paragraph heading = new Paragraph(title, titleFont);
            heading.setAlignment(Element.ALIGN_CENTER);
            heading.setSpacingAfter(18);
            doc.add(heading);

            int colCount = model.getColumnCount();
            PdfPTable pdfTable = new PdfPTable(colCount);
            pdfTable.setWidthPercentage(100);

            // Header row
            for (int c = 0; c < colCount; c++)
                addPdfHeader(pdfTable, model.getColumnName(c));

            // Data rows
            for (int r = 0; r < model.getRowCount(); r++) {
                for (int c = 0; c < colCount; c++) {
                    Object val = model.getValueAt(r, c);
                    pdfTable.addCell(val != null ? val.toString() : "");
                }
            }
            doc.add(pdfTable);
            doc.close();
            LOG.info("PDF exported to '{}'", path);
            return true;
        } catch (Exception e) {
            LOG.error("exportToPdf failed", e);
            return false;
        }
    }

    /**
     * Exports the contents of a JTable to an Excel .xlsx file.
     */
    public static boolean exportToExcel(JTable table, String path, String sheetName) {
        try (Workbook wb = new XSSFWorkbook()) {
            TableModel model = table.getModel();
            Sheet sheet = wb.createSheet(sheetName != null ? sheetName : "Sheet1");

            // Header style
            CellStyle hs = wb.createCellStyle();
            Font hf = wb.createFont();
            hf.setBold(true);
            hf.setColor(IndexedColors.WHITE.getIndex());
            hs.setFont(hf);
            hs.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            hs.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            hs.setAlignment(HorizontalAlignment.CENTER);
            hs.setBorderBottom(BorderStyle.THIN);

            // Header row
            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < model.getColumnCount(); c++) {
                Cell cell = headerRow.createCell(c);
                cell.setCellValue(model.getColumnName(c));
                cell.setCellStyle(hs);
            }

            // Data rows
            for (int r = 0; r < model.getRowCount(); r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < model.getColumnCount(); c++) {
                    Object val = model.getValueAt(r, c);
                    row.createCell(c).setCellValue(val != null ? val.toString() : "");
                }
            }

            for (int c = 0; c < model.getColumnCount(); c++) sheet.autoSizeColumn(c);

            try (FileOutputStream fos = new FileOutputStream(path)) { wb.write(fos); }
            LOG.info("Excel exported to '{}'", path);
            return true;
        } catch (IOException e) {
            LOG.error("exportToExcel failed", e);
            return false;
        }
    }

    // ── List-based exports (original methods — kept for backward compatibility) ──

    /** Exports attendance list to a PDF file. Returns true on success. */
    public static boolean exportAttendanceToPDF(List<AttendanceRecord> records, String path) {
        try {
            Document doc = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
            PdfWriter.getInstance(doc, new FileOutputStream(path));
            doc.open();

            com.itextpdf.text.Font titleFont =
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, BaseColor.DARK_GRAY);
            Paragraph title = new Paragraph("Attendance Report", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            title.setSpacingAfter(20);
            doc.add(title);

            PdfPTable table = new PdfPTable(6);
            table.setWidthPercentage(100);
            table.setWidths(new float[]{0.5f, 2f, 1.5f, 1.5f, 1.5f, 1f});

            for (String h : new String[]{"No.", "Name", "Department", "Date", "Check-in", "Status"})
                addPdfHeader(table, h);

            int no = 1;
            for (AttendanceRecord r : records) {
                table.addCell(String.valueOf(no++));
                table.addCell(nvl(r.getUserName()));
                table.addCell(nvl(r.getDepartment()));
                table.addCell(r.getDate()    != null ? r.getDate().format(D)    : "");
                table.addCell(r.getCheckIn() != null ? r.getCheckIn().format(DT): "");
                PdfPCell sc = new PdfPCell(new Phrase(nvl(r.getStatus())));
                sc.setBackgroundColor("Present".equals(r.getStatus()) ? new BaseColor(39, 174, 96)
                        : "Late".equals(r.getStatus())    ? new BaseColor(243, 156, 18)
                        : new BaseColor(192, 57, 43));
                sc.setHorizontalAlignment(Element.ALIGN_CENTER);
                table.addCell(sc);
            }
            doc.add(table);
            doc.close();
            LOG.info("PDF exported to '{}'", path);
            return true;
        } catch (Exception e) {
            LOG.error("PDF export failed", e);
            return false;
        }
    }

    /** Exports attendance list to an Excel .xlsx file. Returns true on success. */
    public static boolean exportAttendanceToExcel(List<AttendanceRecord> records, String path) {
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("Attendance");
            CellStyle hs = wb.createCellStyle();
            Font hf = wb.createFont();
            hf.setBold(true);
            hf.setColor(IndexedColors.WHITE.getIndex());
            hs.setFont(hf);
            hs.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            hs.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            hs.setAlignment(HorizontalAlignment.CENTER);
            hs.setBorderBottom(BorderStyle.THIN);

            String[] cols = {"No.", "Name", "Department", "Date", "Check-in", "Status", "Confidence"};
            Row hr = sheet.createRow(0);
            for (int i = 0; i < cols.length; i++) {
                Cell c = hr.createCell(i); c.setCellValue(cols[i]); c.setCellStyle(hs);
            }

            int rn = 1;
            for (AttendanceRecord r : records) {
                Row row = sheet.createRow(rn++);
                row.createCell(0).setCellValue(rn - 1);
                row.createCell(1).setCellValue(nvl(r.getUserName()));
                row.createCell(2).setCellValue(nvl(r.getDepartment()));
                row.createCell(3).setCellValue(r.getDate()    != null ? r.getDate().format(D)    : "");
                row.createCell(4).setCellValue(r.getCheckIn() != null ? r.getCheckIn().format(DT): "");
                row.createCell(5).setCellValue(nvl(r.getStatus()));
                row.createCell(6).setCellValue(String.format("%.1f", r.getConfidence()));
            }
            for (int i = 0; i < cols.length; i++) sheet.autoSizeColumn(i);
            try (FileOutputStream fos = new FileOutputStream(path)) { wb.write(fos); }
            LOG.info("Excel exported to '{}'", path);
            return true;
        } catch (IOException e) {
            LOG.error("Excel export failed", e);
            return false;
        }
    }

    // ── Shared helpers ────────────────────────────────────────

    private static void addPdfHeader(PdfPTable t, String text) {
        com.itextpdf.text.Font f = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, BaseColor.WHITE);
        PdfPCell c = new PdfPCell(new Phrase(text, f));
        c.setBackgroundColor(new BaseColor(41, 128, 185));
        c.setHorizontalAlignment(Element.ALIGN_CENTER);
        c.setPadding(6);
        t.addCell(c);
    }

    private static String nvl(String s) { return s != null ? s : ""; }
}