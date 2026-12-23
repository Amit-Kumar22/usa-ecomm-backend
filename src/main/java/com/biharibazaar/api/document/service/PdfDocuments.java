package com.biharibazaar.api.document.service;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.text.LatinText;
import com.biharibazaar.api.company.domain.CompanySettings;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderItem;
import com.biharibazaar.api.order.domain.ShippingAddress;
import com.biharibazaar.api.shipping.domain.Shipment;
import com.biharibazaar.api.shipping.domain.ShipmentItem;
import com.biharibazaar.api.shipping.domain.ShipmentKind;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Lays out the PDFs. All text is converted to plain Latin letters, because the standard PDF fonts would
 * drop anything else.
 */
@Component
public class PdfDocuments {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final ZoneId WAREHOUSE_ZONE = ZoneId.of("Asia/Kolkata");
    private static final Color HEADER = new Color(244, 238, 230);
    private static final Font TITLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
    private static final Font BOLD = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
    private static final Font TEXT = FontFactory.getFont(FontFactory.HELVETICA, 9);

    public byte[] customerInvoice(CustomerOrder order, CompanySettings seller, String number, Instant issuedAt) {
        return render("Tax Invoice", document -> {
            document.add(parties(seller, order, "Seller", "Bill and ship to"));
            document.add(facts("Invoice number", number, "Invoice date", date(issuedAt),
                    "Order number", order.getOrderNumber(), "Paid on", date(order.getPaidAt()),
                    "Currency", order.getCurrency(), "Incoterm", order.getIncoterm()));
            PdfPTable items = table(new float[]{4.4f, 1.6f, 0.8f, 1.6f, 1.6f}, "Item", "HS code", "Qty", "Unit price", "Amount");
            for (OrderItem item : order.getItems()) {
                row(items, 2, name(item), item.getHsCode(), Integer.toString(item.getQuantity()),
                        amount(order.money(item.getRegularUnitPriceMinor())),
                        amount(order.money(item.getRegularUnitPriceMinor()).times(item.getQuantity())));
            }
            document.add(items);
            PdfPTable totals = totals();
            total(totals, "Items", order.money(order.getItemsSubtotalMinor()));
            total(totals, "Item discount", order.money(order.getItemDiscountMinor()).negate());
            if (order.getComboDiscountMinor() > 0) {
                total(totals, "Combo discount", order.money(order.getComboDiscountMinor()).negate());
            }
            total(totals, "Coupon discount", order.money(order.getCouponDiscountMinor()).negate());
            total(totals, "Shipping", order.money(order.getShippingFeeMinor()));
            total(totals, "Packaging", order.money(order.getPackagingFeeMinor()));
            total(totals, "US import duties", order.money(order.getImportDutiesMinor()));
            total(totals, "Customs fees", order.money(order.getCustomsFeesMinor()));
            total(totals, "US sales tax (" + order.getShippingAddress().getStateCode() + ")",
                    order.money(order.getSalesTaxMinor()));
            if (order.getPointsDiscountMinor() > 0) {
                total(totals, "Loyalty points (" + order.getPointsRedeemed() + ")",
                        order.money(order.getPointsDiscountMinor()).negate());
            }
            if (order.getStoreCreditMinor() > 0) {
                total(totals, "Store credit", order.money(order.getStoreCreditMinor()).negate());
            }
            total(totals, "Total paid", order.total());
            document.add(totals);
            document.add(text("Delivered Duty Paid: nothing is due on delivery. Later refunds are not shown here."));
        });
    }

    public byte[] commercialInvoice(CustomerOrder order, Shipment shipment, CompanySettings exporter, String number,
                                    Instant issuedAt) {
        boolean original = shipment.getKind() == ShipmentKind.ORIGINAL;
        List<Map.Entry<ShipmentItem, CustomsLine>> lines = shipment.getItems().stream()
                .flatMap(item -> CustomsLine.of(order, item.getOrderItem(), item.getQuantity()).stream()
                        .map(line -> Map.entry(item, line))).toList();
        Money goods = lines.stream().map(entry -> entry.getValue().total()).reduce(order.money(0), Money::plus);
        return render("Commercial Invoice", document -> {
            document.add(parties(exporter, order, "Exporter", "Consignee"));
            document.add(facts("Invoice number", number, "Invoice date", date(issuedAt),
                    "Order number", order.getOrderNumber(), "Incoterm", order.getIncoterm(),
                    "Country of origin", "India", "Country of destination", "United States of America",
                    "Reason for export", original ? "Sale" : "Free replacement of sold goods. Value for customs only",
                    "Currency", order.getCurrency(),
                    "Air waybill", orDash(shipment.getTrackingNumber()), "FDA Prior Notice", orDash(shipment.getPriorNoticeNumber())));
            PdfPTable items = table(new float[]{3.8f, 1.5f, 1.1f, 0.8f, 1.5f, 1.3f, 1.5f}, "Description of goods", "HS code",
                    "Origin", "Qty", "Net weight", "Unit value", "Total value");
            for (Map.Entry<ShipmentItem, CustomsLine> entry : lines) {
                ShipmentItem shipped = entry.getKey();
                CustomsLine line = entry.getValue();
                row(items, 3, customsDescription(shipped), line.item().getHsCode(), line.item().getCountryOfOrigin(),
                        Integer.toString(line.quantity()), kg(shipped.netWeightG() * line.quantity()),
                        amount(line.unitValue()), amount(line.total()));
            }
            document.add(items);
            PdfPTable totals = totals();
            total(totals, "Value of goods (customs value)", goods);
            if (original) {
                total(totals, "International freight", order.money(order.getShippingFeeMinor()));
                total(totals, "Total value", goods.plus(order.money(order.getShippingFeeMinor())));
            } else {
                total(totals, "Total value", goods);
            }
            document.add(totals);
            document.add(weights(shipment));
            document.add(text("The exporter pays the US import duties and fees (DDP). We declare that this invoice shows the "
                    + "actual price and description of the goods, and that all details are true and correct."));
            document.add(text("Authorised signature: ______________________________"));
        });
    }

    public byte[] packingList(CustomerOrder order, Shipment shipment, CompanySettings exporter, String number,
                              Instant issuedAt) {
        return render("Packing List", document -> {
            document.add(parties(exporter, order, "Exporter", "Consignee"));
            document.add(facts("Packing list number", number, "Date", date(issuedAt),
                    "Order number", order.getOrderNumber(), "Air waybill", orDash(shipment.getTrackingNumber())));
            PdfPTable items = table(new float[]{4.2f, 2f, 1.6f, 0.8f, 1.6f}, "Description of goods", "SKU", "HS code", "Qty",
                    "Net weight");
            for (ShipmentItem item : shipment.getItems()) {
                row(items, 3, name(item), item.sku(), item.getOrderItem().getHsCode(),
                        Integer.toString(item.getQuantity()), kg(item.netWeightG() * item.getQuantity()));
            }
            document.add(items);
            document.add(weights(shipment));
        });
    }

    private static byte[] render(String title, Consumer<Document> body) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 36, 36, 36, 36);
        PdfWriter.getInstance(document, out);
        document.addTitle(title);
        document.open();
        Paragraph heading = new Paragraph(title, TITLE);
        heading.setSpacingAfter(10);
        document.add(heading);
        body.accept(document);
        document.close();
        return out.toByteArray();
    }

    private static PdfPTable parties(CompanySettings company, CustomerOrder order, String companyLabel,
                                     String customerLabel) {
        ShippingAddress to = order.getShippingAddress();
        PdfPTable table = new PdfPTable(2);
        table.setWidthPercentage(100);
        table.addCell(party(companyLabel, company.getLegalName(), company.getAddressLine1(), company.getAddressLine2(),
                company.getCity() + ", " + company.getState() + " " + company.getPostalCode() + ", " + company.getCountryCode(),
                company.getPhone() + "  " + company.getEmail(), labelled("IEC", company.getIec()),
                labelled("GSTIN", company.getGstin()), labelled("FSSAI", company.getFssaiLicenseNo()),
                labelled("FDA registration", company.getFdaRegistrationNo())));
        table.addCell(party(customerLabel, to.getFullName(), to.getLine1(), to.getLine2(),
                to.getCity() + ", " + to.getStateCode() + " " + to.getZip() + ", " + to.getCountryCode(), to.getPhone()));
        return table;
    }

    private static PdfPCell party(String label, String... lines) {
        PdfPCell cell = new PdfPCell();
        cell.setPadding(6);
        cell.addElement(new Phrase(label, BOLD));
        for (String line : lines) {
            if (line != null) {
                cell.addElement(new Phrase(LatinText.of(line), TEXT));
            }
        }
        return cell;
    }

    private static PdfPTable facts(String... labelsAndValues) {
        PdfPTable table = new PdfPTable(new float[]{1.4f, 2f, 1.4f, 2f});
        table.setWidthPercentage(100);
        table.setSpacingBefore(8);
        table.setSpacingAfter(8);
        for (int i = 0; i < labelsAndValues.length; i++) {
            table.addCell(new Phrase(LatinText.of(labelsAndValues[i]), i % 2 == 0 ? BOLD : TEXT));
        }
        return table;
    }

    private static PdfPTable table(float[] widths, String... headers) {
        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        for (String header : headers) {
            PdfPCell cell = new PdfPCell(new Phrase(header, BOLD));
            cell.setBackgroundColor(HEADER);
            cell.setPadding(4);
            table.addCell(cell);
        }
        return table;
    }

    /**
     * @param firstNumber cells from this one on are aligned to the right
     */
    private static void row(PdfPTable table, int firstNumber, String... values) {
        for (int i = 0; i < values.length; i++) {
            PdfPCell cell = new PdfPCell(new Phrase(LatinText.of(values[i]), TEXT));
            cell.setPadding(4);
            cell.setHorizontalAlignment(i >= firstNumber ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
            table.addCell(cell);
        }
    }

    private static PdfPTable totals() {
        PdfPTable table = new PdfPTable(new float[]{3f, 1.4f});
        table.setWidthPercentage(50);
        table.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.setSpacingBefore(8);
        table.setSpacingAfter(8);
        return table;
    }

    private static void total(PdfPTable table, String label, Money amount) {
        row(table, 1, label, amount(amount) + " " + amount.currency());
    }

    private static PdfPTable weights(Shipment shipment) {
        return facts("Packages", "1", "Box (cm)", "%s x %s x %s".formatted(cm(shipment.getLengthMm()),
                        cm(shipment.getWidthMm()), cm(shipment.getHeightMm())),
                "Total net weight", kg(shipment.netWeightG()), "Total gross weight", kg(shipment.getGrossWeightG()));
    }

    private static Paragraph text(String text) {
        Paragraph paragraph = new Paragraph(text, TEXT);
        paragraph.setSpacingBefore(8);
        return paragraph;
    }

    private static String name(OrderItem item) {
        return item.getProductName() + " (" + item.getVariantName() + ")";
    }

    private static String name(ShipmentItem item) {
        return item.getOrderItem().getProductName() + " (" + item.variantName() + ")";
    }

    /**
     * Customs needs what the goods are made of for clothing, and notes a size exchange.
     */
    private static String customsDescription(ShipmentItem item) {
        String material = item.getOrderItem().getMaterial();
        String description = material == null ? name(item) : name(item) + ", " + material;
        return item.isExchange() ? description + ". Size exchange for " + item.getOrderItem().getSku() : description;
    }

    private static String labelled(String label, String value) {
        return value == null ? null : label + ": " + value;
    }

    private static String orDash(String value) {
        return value == null ? "-" : value;
    }

    private static String amount(Money money) {
        return money.toMajor().toPlainString();
    }

    private static String kg(int grams) {
        return BigDecimal.valueOf(grams, 3).toPlainString() + " kg";
    }

    private static String cm(int millimetres) {
        return BigDecimal.valueOf(millimetres, 1).toPlainString();
    }

    private static String date(Instant instant) {
        return DATE.format(instant.atZone(WAREHOUSE_ZONE));
    }
}
