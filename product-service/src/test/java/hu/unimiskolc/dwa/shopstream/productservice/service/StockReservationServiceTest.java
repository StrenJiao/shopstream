package hu.unimiskolc.dwa.shopstream.productservice.service;

import hu.unimiskolc.dwa.shopstream.common.events.OrderEvent;
import hu.unimiskolc.dwa.shopstream.productservice.domain.ProcessedOrder;
import hu.unimiskolc.dwa.shopstream.productservice.domain.Product;
import hu.unimiskolc.dwa.shopstream.productservice.repository.ProcessedOrderRepository;
import hu.unimiskolc.dwa.shopstream.productservice.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockReservationServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProcessedOrderRepository processedOrderRepository;

    private StockReservationService service;
    private Product keyboard;
    private Product monitor;

    @BeforeEach
    void setUp() {
        service = new StockReservationService(productRepository, processedOrderRepository);
        keyboard = new Product("Keyboard", "desc", "peripherals", new BigDecimal("89.90"), 10);
        monitor = new Product("Monitor", "desc", "displays", new BigDecimal("249.00"), 5);
        ReflectionTestUtils.setField(keyboard, "id", 1L);
        ReflectionTestUtils.setField(monitor, "id", 2L);
    }

    @Test
    void reservesEveryLineAndWritesTheLedgerInOneCall() {
        when(processedOrderRepository.findById(100L)).thenReturn(Optional.empty());
        when(productRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(keyboard));
        when(productRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(monitor));

        StockReservationResult result = service.reserve(event(100L, line(1L, 2), line(2L, 1)));

        assertThat(result.reserved()).isTrue();
        assertThat(keyboard.getStock()).isEqualTo(8);
        assertThat(monitor.getStock()).isEqualTo(4);
        assertThat(result.productUpdates()).hasSize(2);

        ArgumentCaptor<ProcessedOrder> ledger = ArgumentCaptor.forClass(ProcessedOrder.class);
        verify(processedOrderRepository).save(ledger.capture());
        assertThat(ledger.getValue().getOutcome()).isEqualTo(ProcessedOrder.Outcome.RESERVED);
        assertThat(ledger.getValue().getOrderId()).isEqualTo(100L);
    }

    @Test
    void replayedOrderDoesNotTouchStock() {
        when(processedOrderRepository.findById(100L))
                .thenReturn(Optional.of(new ProcessedOrder(100L, ProcessedOrder.Outcome.RESERVED,
                        null, Instant.now())));

        StockReservationResult result = service.reserve(event(100L, line(1L, 2)));

        assertThat(result.reserved()).isTrue();
        assertThat(result.productUpdates()).isEmpty();
        verifyNoInteractions(productRepository);
    }

    @Test
    void insufficientStockRejectsTheWholeOrderWithoutDecrementing() {
        when(processedOrderRepository.findById(100L)).thenReturn(Optional.empty());
        when(productRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(keyboard));
        when(productRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(monitor));

        StockReservationResult result = service.reserve(event(100L, line(1L, 2), line(2L, 99)));

        assertThat(result.reserved()).isFalse();
        assertThat(result.reason()).contains("Not enough stock for product 2");
        assertThat(keyboard.getStock()).isEqualTo(10);
        assertThat(monitor.getStock()).isEqualTo(5);

        ArgumentCaptor<ProcessedOrder> ledger = ArgumentCaptor.forClass(ProcessedOrder.class);
        verify(processedOrderRepository).save(ledger.capture());
        assertThat(ledger.getValue().getOutcome()).isEqualTo(ProcessedOrder.Outcome.REJECTED);
    }

    @Test
    void duplicateLinesAreAggregatedBeforeCheckingStock() {
        when(processedOrderRepository.findById(100L)).thenReturn(Optional.empty());
        when(productRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(keyboard));

        StockReservationResult result = service.reserve(event(100L, line(1L, 6), line(1L, 6)));

        assertThat(result.reserved()).isFalse();
        assertThat(keyboard.getStock()).isEqualTo(10);
        verify(productRepository, never()).save(any(Product.class));
    }

    private static OrderEvent event(Long orderId, OrderEvent.OrderLine... lines) {
        return OrderEvent.placed(orderId, List.of(lines), BigDecimal.TEN, Instant.now());
    }

    private static OrderEvent.OrderLine line(Long productId, int quantity) {
        return new OrderEvent.OrderLine(productId, quantity, BigDecimal.ONE);
    }
}
