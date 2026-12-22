package org.catalyst.model.payment;

public record PaymentResult(PaymentStatus status, String providerReference) {

    public static PaymentResult confirmed(String prefix) {
        String reference = prefix + "-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return new PaymentResult(PaymentStatus.CONFIRMED, reference);
    }

    public boolean isConfirmed() {
        return status == PaymentStatus.CONFIRMED;
    }
}