package com.smartslot.receipt.service;

import com.smartslot.receipt.dto.ReceiptItemResponse;
import com.smartslot.receipt.dto.ReceiptPaymentResponse;
import com.smartslot.receipt.dto.ReceiptResponse;
import com.smartslot.receipt.entity.DiscountType;
import com.smartslot.receipt.entity.PaymentStatus;
import com.smartslot.receipt.entity.ReceiptItemType;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Zero-dependency, standards-compliant PDF 1.4 generator for SmartSlot digital receipts.
 * Uses built-in Type1 Helvetica / Helvetica-Bold fonts (WinAnsi encoding) and produces
 * crisp A4 vector receipts suitable for direct download, printing, and sharing.
 */
@Component
public class ReceiptPdfGenerator {

    private static final float PAGE_WIDTH = 595.28f;  // A4
    private static final float PAGE_HEIGHT = 841.89f; // A4
    private static final float MARGIN = 44f;
    private static final float CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2);

    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    public byte[] generate(ReceiptResponse receipt) {
        StringBuilder ops = new StringBuilder(4096);
        ZoneId zone = resolveZone(receipt.shopTimezone());
        String curr = receipt.currency() != null && !receipt.currency().isBlank() ? receipt.currency() : "INR";

        // 1. Header Banner (Deep Indigo)
        float headerHeight = 96f;
        float headerY = PAGE_HEIGHT - headerHeight;
        fillRect(ops, 0, headerY, PAGE_WIDTH, headerHeight, 0.118f, 0.106f, 0.294f);
        // Subtle violet bottom accent bar
        fillRect(ops, 0, headerY, PAGE_WIDTH, 4f, 0.310f, 0.275f, 0.898f);

        drawText(ops, MARGIN, PAGE_HEIGHT - 36f, 18, true, 1, 1, 1, receipt.shopName());
        String shopMeta = joinNonBlank(" | ", receipt.shopAddress(), receipt.shopPhone());
        if (!shopMeta.isBlank()) {
            drawText(ops, MARGIN, PAGE_HEIGHT - 55f, 9, false, 0.82f, 0.84f, 0.96f, truncate(shopMeta, 72));
        }
        drawText(ops, MARGIN, PAGE_HEIGHT - 74f, 8.5f, false, 0.72f, 0.75f, 0.92f, "SmartSlot Digital Receipt");

        // Right-aligned Receipt # & Status Badge
        drawTextRight(ops, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 36f, 13, true, 1, 1, 1, "RECEIPT");
        drawTextRight(ops, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 53f, 9.5f, false, 0.90f, 0.92f, 1f, receipt.receiptNumber());
        String statusLabel = formatStatusLabel(receipt.paymentStatus());
        float[] badgeColor = statusBadgeRgb(receipt.paymentStatus());
        float badgeW = Math.max(76f, statusLabel.length() * 6.4f + 18f);
        float badgeX = PAGE_WIDTH - MARGIN - badgeW;
        float badgeY = PAGE_HEIGHT - 78f;
        fillRect(ops, badgeX, badgeY, badgeW, 18f, badgeColor[0], badgeColor[1], badgeColor[2]);
        drawTextCenter(ops, badgeX + badgeW / 2f, badgeY + 5.5f, 8, true, 1, 1, 1, statusLabel);

        float y = headerY - 28f;

        // 2. Billed To & Visit Details Two-Column Box
        float infoBoxH = 82f;
        fillRect(ops, MARGIN, y - infoBoxH, CONTENT_WIDTH, infoBoxH, 0.973f, 0.980f, 0.992f);
        strokeRect(ops, MARGIN, y - infoBoxH, CONTENT_WIDTH, infoBoxH, 0.886f, 0.910f, 0.941f, 0.75f);

        float leftX = MARGIN + 14f;
        float rightColX = MARGIN + CONTENT_WIDTH * 0.54f;

        drawText(ops, leftX, y - 18f, 7.5f, true, 0.45f, 0.49f, 0.56f, "BILLED TO");
        drawText(ops, leftX, y - 34f, 11, true, 0.08f, 0.09f, 0.14f, truncate(receipt.customerName(), 34));
        String contact = joinNonBlank(" | ", receipt.customerPhone(), receipt.customerEmail());
        if (!contact.isBlank()) {
            drawText(ops, leftX, y - 50f, 8.5f, false, 0.35f, 0.39f, 0.46f, truncate(contact, 46));
        }
        if (receipt.bookingReference() != null) {
            drawText(ops, leftX, y - 66f, 8.5f, false, 0.35f, 0.39f, 0.46f, "Booking Ref: #" + receipt.bookingReference());
        }

        drawText(ops, rightColX, y - 18f, 7.5f, true, 0.45f, 0.49f, 0.56f, "VISIT DETAILS");
        drawText(ops, rightColX, y - 34f, 8.8f, false, 0.22f, 0.25f, 0.32f,
                "Date: " + formatInstant(receipt.appointmentStartTime(), zone));
        drawText(ops, rightColX, y - 49f, 8.8f, false, 0.22f, 0.25f, 0.32f,
                "Staff: " + truncate(receipt.employeeName() != null ? receipt.employeeName() : "—", 30));
        Instant issued = receipt.issuedAt() != null ? receipt.issuedAt() : receipt.createdAt();
        drawText(ops, rightColX, y - 64f, 8.8f, false, 0.22f, 0.25f, 0.32f,
                "Issued: " + formatInstant(issued, zone));

        y -= (infoBoxH + 24f);

        // 3. Itemized Services & Charges Table
        drawText(ops, MARGIN, y, 9, true, 0.118f, 0.106f, 0.294f, "SERVICES & CHARGES");
        y -= 10f;
        fillRect(ops, MARGIN, y - 22f, CONTENT_WIDTH, 22f, 0.945f, 0.953f, 0.976f);
        drawText(ops, MARGIN + 10f, y - 14.5f, 8, true, 0.30f, 0.34f, 0.42f, "DESCRIPTION");
        drawText(ops, MARGIN + 305f, y - 14.5f, 8, true, 0.30f, 0.34f, 0.42f, "TYPE");
        drawTextRight(ops, MARGIN + 410f, y - 14.5f, 8, true, 0.30f, 0.34f, 0.42f, "QTY");
        drawTextRight(ops, PAGE_WIDTH - MARGIN - 10f, y - 14.5f, 8, true, 0.30f, 0.34f, 0.42f, "AMOUNT");
        y -= 22f;

        List<ReceiptItemResponse> items = receipt.items() != null ? receipt.items() : List.of();
        int maxRows = Math.min(items.size(), 14);
        for (int i = 0; i < maxRows; i++) {
            ReceiptItemResponse item = items.get(i);
            float rowH = 22f;
            if (i % 2 == 1) {
                fillRect(ops, MARGIN, y - rowH, CONTENT_WIDTH, rowH, 0.988f, 0.990f, 0.996f);
            }
            drawLine(ops, MARGIN, y - rowH, PAGE_WIDTH - MARGIN, y - rowH, 0.91f, 0.92f, 0.95f, 0.5f);
            drawText(ops, MARGIN + 10f, y - 14.5f, 9, false, 0.12f, 0.15f, 0.22f, truncate(item.label(), 46));
            String typeLabel = item.itemType() == ReceiptItemType.CHARGE ? "Add-on" : "Service";
            drawText(ops, MARGIN + 305f, y - 14.5f, 8, false, 0.42f, 0.46f, 0.54f, typeLabel);
            drawTextRight(ops, MARGIN + 410f, y - 14.5f, 9, false, 0.30f, 0.34f, 0.42f, String.valueOf(item.quantity()));
            drawTextRight(ops, PAGE_WIDTH - MARGIN - 10f, y - 14.5f, 9, true, 0.12f, 0.15f, 0.22f,
                    formatMoney(item.lineTotal(), curr));
            y -= rowH;
        }
        if (items.size() > maxRows) {
            drawText(ops, MARGIN + 10f, y - 14f, 8, false, 0.45f, 0.49f, 0.56f,
                    "... and " + (items.size() - maxRows) + " more item(s)");
            y -= 20f;
        }

        // 4. Totals Summary Box (Right-aligned)
        y -= 14f;
        float totX = PAGE_WIDTH - MARGIN - 235f;
        float totValX = PAGE_WIDTH - MARGIN - 10f;

        drawSummaryRow(ops, totX, totValX, y, "Services Subtotal", formatMoney(receipt.subtotal(), curr), false, 0.28f, 0.32f, 0.40f);
        y -= 17f;

        if (receipt.additionalChargesTotal() != null && receipt.additionalChargesTotal().compareTo(BigDecimal.ZERO) > 0) {
            drawSummaryRow(ops, totX, totValX, y, "Additional Charges",
                    "+ " + formatMoney(receipt.additionalChargesTotal(), curr), false, 0.28f, 0.32f, 0.40f);
            y -= 17f;
        }

        if (receipt.discountAmount() != null && receipt.discountAmount().compareTo(BigDecimal.ZERO) > 0) {
            String discLabel = receipt.discountType() == DiscountType.PERCENT
                    ? "Discount (" + stripTrailingZeros(receipt.discountValue()) + "%)"
                    : "Discount";
            drawSummaryRow(ops, totX, totValX, y, discLabel,
                    "- " + formatMoney(receipt.discountAmount(), curr), false, 0.05f, 0.58f, 0.53f);
            y -= 17f;
            if (receipt.discountReason() != null && !receipt.discountReason().isBlank()) {
                drawText(ops, totX, y + 3f, 7.2f, false, 0.46f, 0.50f, 0.57f, truncate(receipt.discountReason(), 42));
                y -= 13f;
            }
        }

        // Grand Total bar
        y -= 4f;
        fillRect(ops, totX - 10f, y - 24f, 255f, 26f, 0.945f, 0.949f, 0.996f);
        drawLine(ops, totX - 10f, y + 2f, PAGE_WIDTH - MARGIN, y + 2f, 0.310f, 0.275f, 0.898f, 1.0f);
        drawText(ops, totX, y - 14.5f, 10, true, 0.118f, 0.106f, 0.294f, "TOTAL");
        drawTextRight(ops, totValX, y - 14.5f, 11, true, 0.118f, 0.106f, 0.294f, formatMoney(receipt.totalAmount(), curr));
        y -= 36f;

        drawSummaryRow(ops, totX, totValX, y, "Amount Paid", formatMoney(receipt.amountPaid(), curr), true, 0.05f, 0.58f, 0.42f);
        y -= 17f;
        boolean hasDue = receipt.balanceDue() != null && receipt.balanceDue().compareTo(BigDecimal.ZERO) > 0;
        drawSummaryRow(ops, totX, totValX, y, "Balance Due", formatMoney(receipt.balanceDue(), curr), true,
                hasDue ? 0.86f : 0.35f, hasDue ? 0.24f : 0.39f, hasDue ? 0.24f : 0.46f);
        y -= 28f;

        // 5. Payment History Table
        List<ReceiptPaymentResponse> payments = receipt.payments() != null ? receipt.payments() : List.of();
        if (!payments.isEmpty() && y > 130f) {
            drawText(ops, MARGIN, y, 9, true, 0.118f, 0.106f, 0.294f, "PAYMENT HISTORY");
            y -= 10f;
            fillRect(ops, MARGIN, y - 20f, CONTENT_WIDTH, 20f, 0.945f, 0.953f, 0.976f);
            drawText(ops, MARGIN + 10f, y - 13.5f, 7.8f, true, 0.30f, 0.34f, 0.42f, "DATE");
            drawText(ops, MARGIN + 160f, y - 13.5f, 7.8f, true, 0.30f, 0.34f, 0.42f, "METHOD");
            drawText(ops, MARGIN + 245f, y - 13.5f, 7.8f, true, 0.30f, 0.34f, 0.42f, "REFERENCE");
            drawTextRight(ops, PAGE_WIDTH - MARGIN - 10f, y - 13.5f, 7.8f, true, 0.30f, 0.34f, 0.42f, "AMOUNT");
            y -= 20f;

            int maxPay = Math.min(payments.size(), 6);
            for (int i = 0; i < maxPay && y > 85f; i++) {
                ReceiptPaymentResponse p = payments.get(i);
                float rowH = 19f;
                drawLine(ops, MARGIN, y - rowH, PAGE_WIDTH - MARGIN, y - rowH, 0.91f, 0.92f, 0.95f, 0.5f);
                drawText(ops, MARGIN + 10f, y - 13f, 8.2f, false, 0.22f, 0.25f, 0.32f, formatInstant(p.paidAt(), zone));
                drawText(ops, MARGIN + 160f, y - 13f, 8.2f, true, 0.18f, 0.20f, 0.32f, String.valueOf(p.paymentMethod()));
                drawText(ops, MARGIN + 245f, y - 13f, 8.2f, false, 0.42f, 0.46f, 0.54f,
                        truncate(p.referenceNote() != null ? p.referenceNote() : "—", 28));
                drawTextRight(ops, PAGE_WIDTH - MARGIN - 10f, y - 13f, 8.5f, true, 0.05f, 0.58f, 0.42f,
                        formatMoney(p.amount(), curr));
                y -= rowH;
            }
            y -= 14f;
        }

        // 6. Notes
        if (receipt.notes() != null && !receipt.notes().isBlank() && y > 80f) {
            drawText(ops, MARGIN, y, 8, true, 0.40f, 0.44f, 0.52f, "NOTES");
            drawText(ops, MARGIN, y - 13f, 8.5f, false, 0.25f, 0.29f, 0.36f, truncate(receipt.notes(), 95));
        }

        // 7. Footer
        drawLine(ops, MARGIN, 52f, PAGE_WIDTH - MARGIN, 52f, 0.88f, 0.90f, 0.94f, 0.7f);
        String issuedBy = receipt.issuedByName() != null ? "Generated by " + receipt.issuedByName() : "Digitally generated receipt";
        drawText(ops, MARGIN, 36f, 8, false, 0.48f, 0.52f, 0.59f, truncate(issuedBy, 56));
        drawTextRight(ops, PAGE_WIDTH - MARGIN, 36f, 8, false, 0.48f, 0.52f, 0.59f,
                "Thank you for choosing " + truncate(receipt.shopName(), 32));

        return assembleSinglePagePdf(ops.toString().getBytes(StandardCharsets.ISO_8859_1));
    }

    private byte[] assembleSinglePagePdf(byte[] contentStream) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(contentStream.length + 1024);
        List<Integer> offsets = new ArrayList<>();

        writeAscii(out, "%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n");

        // Obj 1: Catalog
        offsets.add(out.size());
        writeAscii(out, "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");

        // Obj 2: Pages
        offsets.add(out.size());
        writeAscii(out, "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n");

        // Obj 3: Page
        offsets.add(out.size());
        writeAscii(out, String.format(java.util.Locale.US,
                "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 %.2f %.2f] "
                        + "/Resources << /Font << /F1 4 0 R /F2 5 0 R >> >> /Contents 6 0 R >>\nendobj\n",
                PAGE_WIDTH, PAGE_HEIGHT));

        // Obj 4: Helvetica
        offsets.add(out.size());
        writeAscii(out, "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>\nendobj\n");

        // Obj 5: Helvetica-Bold
        offsets.add(out.size());
        writeAscii(out, "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>\nendobj\n");

        // Obj 6: Content stream
        offsets.add(out.size());
        writeAscii(out, "6 0 obj\n<< /Length " + contentStream.length + " >>\nstream\n");
        out.writeBytes(contentStream);
        writeAscii(out, "\nendstream\nendobj\n");

        // Cross-reference table
        int xrefOffset = out.size();
        writeAscii(out, "xref\n0 " + (offsets.size() + 1) + "\n");
        writeAscii(out, "0000000000 65535 f \n");
        for (Integer off : offsets) {
            writeAscii(out, String.format("%010d 00000 n \n", off));
        }

        // Trailer
        writeAscii(out, "trailer\n<< /Size " + (offsets.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xrefOffset + "\n%%EOF\n");
        return out.toByteArray();
    }

    private void drawSummaryRow(StringBuilder ops, float labelX, float valX, float y,
                                String label, String value, boolean bold, float r, float g, float b) {
        drawText(ops, labelX, y, 9, bold, r, g, b, label);
        drawTextRight(ops, valX, y, 9, bold, r, g, b, value);
    }

    private void fillRect(StringBuilder ops, float x, float y, float w, float h, float r, float g, float b) {
        ops.append(String.format(java.util.Locale.US,
                "%.3f %.3f %.3f rg %.2f %.2f %.2f %.2f re f\n", r, g, b, x, y, w, h));
    }

    private void strokeRect(StringBuilder ops, float x, float y, float w, float h, float r, float g, float b, float lw) {
        ops.append(String.format(java.util.Locale.US,
                "%.3f %.3f %.3f RG %.2f w %.2f %.2f %.2f %.2f re S\n", r, g, b, lw, x, y, w, h));
    }

    private void drawLine(StringBuilder ops, float x1, float y1, float x2, float y2, float r, float g, float b, float lw) {
        ops.append(String.format(java.util.Locale.US,
                "%.3f %.3f %.3f RG %.2f w %.2f %.2f m %.2f %.2f l S\n", r, g, b, lw, x1, y1, x2, y2));
    }

    private void drawText(StringBuilder ops, float x, float y, float size, boolean bold,
                          float r, float g, float b, String text) {
        String safe = escapePdf(text);
        ops.append(String.format(java.util.Locale.US,
                "BT /%s %.2f Tf %.3f %.3f %.3f rg 1 0 0 1 %.2f %.2f Tm (%s) Tj ET\n",
                bold ? "F2" : "F1", size, r, g, b, x, y, safe));
    }

    private void drawTextRight(StringBuilder ops, float rightX, float y, float size, boolean bold,
                               float r, float g, float b, String text) {
        String safe = sanitize(text);
        float estWidth = estimateTextWidth(safe, size, bold);
        drawText(ops, rightX - estWidth, y, size, bold, r, g, b, safe);
    }

    private void drawTextCenter(StringBuilder ops, float centerX, float y, float size, boolean bold,
                                float r, float g, float b, String text) {
        String safe = sanitize(text);
        float estWidth = estimateTextWidth(safe, size, bold);
        drawText(ops, centerX - estWidth / 2f, y, size, bold, r, g, b, safe);
    }

    private float estimateTextWidth(String s, float fontSize, boolean bold) {
        float units = 0f;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ("iIl.,:|!' ".indexOf(c) >= 0) units += 0.28f;
            else if ("mwMW".indexOf(c) >= 0) units += 0.80f;
            else if (Character.isUpperCase(c)) units += 0.66f;
            else if (Character.isDigit(c)) units += 0.56f;
            else units += 0.52f;
        }
        return units * fontSize * (bold ? 1.05f : 1.0f);
    }

    private String escapePdf(String raw) {
        String s = sanitize(raw);
        return s.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }

    private String sanitize(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t') {
                sb.append(' ');
            } else if (c >= 32 && c <= 126) {
                sb.append(c);
            } else if (c == '\u20B9') {
                sb.append("Rs.");
            } else if (c == '\u2013' || c == '\u2014') {
                sb.append('-');
            } else if (c == '\u00B7' || c == '\u2022') {
                sb.append('|');
            } else {
                sb.append(' ');
            }
        }
        return sb.toString();
    }

    private String formatMoney(BigDecimal amount, String currency) {
        BigDecimal val = amount != null ? amount.setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2);
        String prefix = "INR".equalsIgnoreCase(currency) ? "Rs. " : currency + " ";
        return prefix + val.toPlainString();
    }

    private String stripTrailingZeros(BigDecimal val) {
        if (val == null) return "0";
        return val.stripTrailingZeros().toPlainString();
    }

    private String formatStatusLabel(PaymentStatus status) {
        if (status == null) return "PENDING";
        return switch (status) {
            case PAID -> "PAID";
            case PARTIALLY_PAID -> "PARTIAL PAID";
            case UNPAID -> "UNPAID";
            case PENDING_BILL -> "PENDING BILL";
        };
    }

    private float[] statusBadgeRgb(PaymentStatus status) {
        if (status == null) return new float[]{0.45f, 0.49f, 0.56f};
        return switch (status) {
            case PAID -> new float[]{0.05f, 0.58f, 0.42f};
            case PARTIALLY_PAID -> new float[]{0.85f, 0.47f, 0.02f};
            case UNPAID -> new float[]{0.86f, 0.15f, 0.15f};
            case PENDING_BILL -> new float[]{0.39f, 0.40f, 0.95f};
        };
    }

    private ZoneId resolveZone(String tz) {
        if (tz == null || tz.isBlank()) return ZoneId.of("Asia/Kolkata");
        try {
            return ZoneId.of(tz);
        } catch (Exception e) {
            return ZoneId.of("Asia/Kolkata");
        }
    }

    private String formatInstant(Instant instant, ZoneId zone) {
        if (instant == null) return "-";
        return DATE_TIME_FMT.format(instant.atZone(zone));
    }

    private String joinNonBlank(String sep, String... parts) {
        List<String> list = new ArrayList<>();
        for (String p : parts) {
            if (p != null && !p.isBlank()) list.add(p.trim());
        }
        return String.join(sep, list);
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }

    private void writeAscii(ByteArrayOutputStream out, String text) {
        out.writeBytes(text.getBytes(StandardCharsets.ISO_8859_1));
    }
}
