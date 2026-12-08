
package kg.orbita.service;

import kg.orbita.domain.OrderStatus;
import kg.orbita.domain.RideOrder;
import kg.orbita.repo.OrderRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Если водитель не нашелся за заданное время, заказ автоматически отменяется.
 * Время задается в application.yml: orbita.search-timeout-sec (по умолчанию 180 секунд).
 */
@Component
public class SearchTimeoutJob {
    private final OrderRepository orders;
    private final long timeoutSec;

    public SearchTimeoutJob(OrderRepository orders, @Value("${orbita.search-timeout-sec:180}") long timeoutSec) {
        this.orders = orders;
        this.timeoutSec = timeoutSec;
    }

    @Scheduled(fixedDelay = 10000)
    @Transactional
    public void cancelStale() {
        Instant limit = Instant.now().minusSeconds(timeoutSec);
        for (RideOrder o : orders.findByStatus(OrderStatus.SEARCHING)) {
            if (o.getCreatedAt() != null && o.getCreatedAt().isBefore(limit)) {
                o.setStatus(OrderStatus.CANCELLED);
            }
        }
    }
}