package uz.hosil.platform.marketplace.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.hosil.platform.common.error.BusinessConflictException;
import uz.hosil.platform.common.error.ResourceNotFoundException;
import uz.hosil.platform.marketplace.domain.OrderEntity;
import uz.hosil.platform.marketplace.domain.OrderStatusHistoryEntity;
import uz.hosil.platform.marketplace.repository.OrderRepository;
import uz.hosil.platform.marketplace.repository.OrderStatusHistoryRepository;

import java.time.Instant;
import java.util.UUID;

/**
 * Moves paid orders through dispatch and completion.
 * Both transitions check payment clearance while holding the order lock, so a concurrent
 * cancellation cannot slip in between the check and the update.
 */
@Service
@Transactional
public class OrderFulfilmentService {

    private static final Logger log = LoggerFactory.getLogger(OrderFulfilmentService.class);

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository orderStatusHistoryRepository;

    public OrderFulfilmentService(
            OrderRepository orderRepository,
            OrderStatusHistoryRepository orderStatusHistoryRepository
    ) {
        this.orderRepository = orderRepository;
        this.orderStatusHistoryRepository = orderStatusHistoryRepository;
    }

    /** Cargo was handed to the carrier: paid order -> IN_TRANSIT. */
    public void markDispatched(UUID orderId, UUID actorUserId, String actorRole) {
        OrderEntity order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new BusinessConflictException("Cannot dispatch cargo for non-existent order " + orderId));

        if ("CANCELLED".equals(order.getStatus())) {
            throw new BusinessConflictException("Cannot dispatch cargo (PICKED_UP) for cancelled order " + order.getOrderNumber());
        }
        if ("PENDING_PAYMENT".equals(order.getStatus())) {
            throw new BusinessConflictException("Cannot dispatch cargo (PICKED_UP) for order " + order.getOrderNumber()
                    + " with payment pending. Order must be financially cleared and authorized for dispatch before pickup.");
        }
        if (!isPaidAndUndispatched(order)) {
            throw new BusinessConflictException("Cannot dispatch cargo (PICKED_UP) for order " + order.getOrderNumber()
                    + ": order is in status " + order.getStatus() + " which does not constitute verified financial clearance. "
                    + "Physical dispatch authorization is blocked pending resolution of payment settlement (DEC-007).");
        }
        transition(order, "IN_TRANSIT", actorUserId, actorRole, "Yuk tashuvchi tomonidan qabul qilindi");
    }

    /**
     * Buyer confirms receipt: paid or in-transit order -> COMPLETED.
     * Only the buyer can do this, whichever way the goods were delivered. Repeating the call is harmless.
     */
    public void confirmReceipt(UUID orderId, UUID buyerUserId) {
        OrderEntity order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Buyurtma topilmadi: " + orderId));

        if (!order.getBuyerUserId().equals(buyerUserId)) {
            throw new AccessDeniedException("Faqat xaridor buyurtma qabul qilinganini tasdiqlashi mumkin");
        }
        if ("COMPLETED".equals(order.getStatus())) {
            return;
        }
        if (!"IN_TRANSIT".equals(order.getStatus()) && !isPaidAndUndispatched(order)) {
            throw new BusinessConflictException("Toʻlanmagan yoki yopilgan buyurtmani yakunlab boʻlmaydi. Joriy holat: " + order.getStatus());
        }
        order.setCompletedAt(Instant.now());
        transition(order, "COMPLETED", buyerUserId, "BUYER", "Xaridor mahsulotni qabul qilganini tasdiqladi");
    }

    /**
     * CONFIRMED means paid only for input checkout. A wholesale order is CONFIRMED once the seller
     * accepts it and becomes PROCESSING when payment is captured.
     */
    private static boolean isPaidAndUndispatched(OrderEntity order) {
        return switch (order.getStatus()) {
            case "PROCESSING", "READY_FOR_DISPATCH" -> true;
            case "CONFIRMED" -> "INPUT_DIRECT_CHECKOUT".equals(order.getOrderFlowType());
            default -> false;
        };
    }

    private void transition(OrderEntity order, String newStatus, UUID actorUserId, String actorRole, String note) {
        String fromStatus = order.getStatus();
        order.setStatus(newStatus);
        orderRepository.save(order);
        orderStatusHistoryRepository.save(new OrderStatusHistoryEntity(
                UUID.randomUUID(), order.getId(), fromStatus, newStatus, actorUserId, actorRole, note
        ));
        log.info("Order {} transitioned from {} to {}", order.getOrderNumber(), fromStatus, newStatus);
    }
}
