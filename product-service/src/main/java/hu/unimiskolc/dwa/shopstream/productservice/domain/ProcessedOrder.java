package hu.unimiskolc.dwa.shopstream.productservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Idempotency ledger for stock reservation.  The primary key is the order id,
 * so a replayed OrderPlaced event finds the previous outcome and cannot decrement
 * stock a second time.
 */
@Entity
@Table(name = "processed_orders")
public class ProcessedOrder {

    public enum Outcome {
        RESERVED,
        REJECTED
    }

    @Id
    private Long orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Outcome outcome;

    @Column(length = 500)
    private String reason;

    @Column(nullable = false)
    private Instant processedAt;

    protected ProcessedOrder() {
        // for JPA
    }

    public ProcessedOrder(Long orderId, Outcome outcome, String reason, Instant processedAt) {
        this.orderId = orderId;
        this.outcome = outcome;
        this.reason = reason;
        this.processedAt = processedAt;
    }

    public Long getOrderId() {
        return orderId;
    }

    public Outcome getOutcome() {
        return outcome;
    }

    public String getReason() {
        return reason;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
