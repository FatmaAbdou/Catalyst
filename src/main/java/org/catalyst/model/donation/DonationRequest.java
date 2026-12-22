package org.catalyst.model.donation;

import org.catalyst.model.payment.PaymentMethod;

import java.math.BigDecimal;
import java.util.List;

public final class DonationRequest {
    private final String donorId;
    private final DonationType type;
    private final BigDecimal amount;
    private final List<String> items;
    private final BigDecimal estimatedValue;
    private final PaymentMethod method;
    private final String taxId;
    private final boolean includeQrCode;
    private final String paymentDetail;

    private DonationRequest(String donorId, DonationType type, BigDecimal amount, List<String> items,
            BigDecimal estimatedValue, PaymentMethod method, String taxId, boolean includeQrCode, String paymentDetail) {
        this.donorId = donorId;
        this.type = type;
        this.amount = amount;
        this.items = items;
        this.estimatedValue = estimatedValue;
        this.method = method;
        this.taxId = taxId;
        this.includeQrCode = includeQrCode;
        this.paymentDetail = paymentDetail;
    }

    public static DonationRequest monetary(
        String donorId, BigDecimal amount, PaymentMethod method, String paymentDetail, String taxId, boolean includeQrCode) {
        return new DonationRequest(
                donorId, DonationType.MONETARY, amount, List.of(), null, method, taxId, includeQrCode, paymentDetail);
    }

    public static DonationRequest inKind(
            String donorId, List<String> items, BigDecimal estimatedValue, String taxId, boolean includeQrCode, String paymentDetail) {
        return new DonationRequest(
                donorId, DonationType.IN_KIND, null, items, estimatedValue, null, taxId, includeQrCode, paymentDetail);
    }

    public String donorId() { return donorId; }
    public DonationType type() { return type; }
    public BigDecimal amount() { return amount; }
    public List<String> items() { return items; }
    public BigDecimal estimatedValue() { return estimatedValue; }
    public PaymentMethod method() { return method; }
    public String taxId() { return taxId; }
    public boolean includeQrCode() { return includeQrCode; }
    public String paymentDetail() { return paymentDetail; }
}