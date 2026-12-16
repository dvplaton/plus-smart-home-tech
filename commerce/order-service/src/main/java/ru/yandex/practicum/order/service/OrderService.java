package ru.yandex.practicum.order.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.order.client.InventoryClient;
import ru.yandex.practicum.order.client.ProductClient;
import ru.yandex.practicum.order.client.dto.InventoryReserveRequest;
import ru.yandex.practicum.order.client.dto.InventoryReserveResponse;
import ru.yandex.practicum.order.client.dto.ProductResponse;
import ru.yandex.practicum.order.dto.CreateOrderRequest;
import ru.yandex.practicum.order.dto.OrderDto;
import ru.yandex.practicum.order.dto.OrderItemRequest;
import ru.yandex.practicum.order.entity.Order;
import ru.yandex.practicum.order.entity.OrderItem;
import ru.yandex.practicum.order.entity.OrderStatus;
import ru.yandex.practicum.order.exception.NotFoundException;
import ru.yandex.practicum.order.exception.OrderProcessingException;
import ru.yandex.practicum.order.mapper.OrderMapper;
import ru.yandex.practicum.order.repository.OrderRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final OrderMapper orderMapper;
    private final ProductClient productClient;
    private final InventoryClient inventoryClient;

    /**
     * Сценарий оформления заказа. Метод намеренно НЕ помечен @Transactional:
     * удалённые HTTP-вызовы не должны выполняться внутри открытой DB-транзакции.
     * Запись заказа выполняется одной короткой транзакцией внутри orderRepository.save().
     */
    public OrderDto create(CreateOrderRequest request) {
        // 1. Данные товаров: каждый productId запрашивается ровно один раз.
        Map<Long, ProductResponse> products = loadProducts(request.items());
        // 2. Суммарное количество по каждому productId.
        Map<Long, Integer> totalQuantities = totalQuantities(request.items());

        // 3. Резервирование + сохранение; успешные резервы помним для компенсации.
        List<InventoryReserveRequest> reserved = new ArrayList<>();
        try {
            reserveAll(totalQuantities, reserved);
            Order order = buildOrder(request, products);
            return orderMapper.toDto(orderRepository.save(order));
        } catch (RuntimeException e) {
            releaseAll(reserved);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public OrderDto getById(Long id) {
        return orderMapper.toDto(orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Заказ не найден: id=" + id)));
    }

    @Transactional(readOnly = true)
    public List<OrderDto> getAll() {
        return orderRepository.findAll().stream().map(orderMapper::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<OrderDto> getByEmail(String email) {
        return orderRepository.findByCustomerEmail(email).stream().map(orderMapper::toDto).toList();
    }

    private Map<Long, ProductResponse> loadProducts(List<OrderItemRequest> items) {
        Map<Long, ProductResponse> products = new LinkedHashMap<>();
        for (OrderItemRequest item : items) {
            if (!products.containsKey(item.productId())) {
                products.put(item.productId(), fetchActiveProduct(item.productId()));
            }
        }
        return products;
    }

    private ProductResponse fetchActiveProduct(Long productId) {
        ProductResponse product;
        try {
            product = productClient.getById(productId);
        } catch (FeignException.NotFound e) {
            throw new OrderProcessingException("Товар не найден: productId=" + productId, e);
        } catch (FeignException e) {
            log.error("Ошибка product-service при получении товара {}: status={}", productId, e.status(), e);
            throw new OrderProcessingException(
                    "Не удалось получить данные товара productId=" + productId
                            + ". Каталог товаров временно недоступен, попробуйте позже", e);
        }
        if (product == null) {
            throw new OrderProcessingException("Товар не найден: productId=" + productId);
        }
        if (!Boolean.TRUE.equals(product.active())) {
            throw new OrderProcessingException("Товар снят с продажи: productId=" + productId);
        }
        return product;
    }

    private Map<Long, Integer> totalQuantities(List<OrderItemRequest> items) {
        Map<Long, Integer> totals = new LinkedHashMap<>();
        for (OrderItemRequest item : items) {
            totals.merge(item.productId(), item.quantity(), Integer::sum);
        }
        return totals;
    }

    private void reserveAll(Map<Long, Integer> totalQuantities, List<InventoryReserveRequest> reserved) {
        for (Map.Entry<Long, Integer> entry : totalQuantities.entrySet()) {
            InventoryReserveRequest request = new InventoryReserveRequest(entry.getKey(), entry.getValue());
            reserve(request);
            reserved.add(request);
        }
    }

    private void reserve(InventoryReserveRequest request) {
        InventoryReserveResponse response;
        try {
            response = inventoryClient.reserve(request);
        } catch (FeignException.NotFound e) {
            throw new OrderProcessingException(
                    "Складская запись не найдена для товара productId=" + request.productId(), e);
        } catch (FeignException.Conflict e) {
            throw new OrderProcessingException(
                    "Недостаточно товара на складе: productId=" + request.productId(), e);
        } catch (FeignException e) {
            log.error("Ошибка inventory-service при резервировании {}: status={}", request, e.status(), e);
            throw new OrderProcessingException(
                    "Не удалось зарезервировать товар productId=" + request.productId()
                            + ". Складской сервис временно недоступен, попробуйте позже", e);
        }
        if (response == null || !response.success()) {
            throw new OrderProcessingException(
                    "Недостаточно товара на складе: productId=" + request.productId());
        }
    }

    private Order buildOrder(CreateOrderRequest request, Map<Long, ProductResponse> products) {
        Order order = new Order();
        order.setCustomerName(request.customerName());
        order.setCustomerEmail(request.customerEmail());
        order.setStatus(OrderStatus.CONFIRMED);
        order.setStatusDetails("Заказ подтверждён, товары зарезервированы");
        order.setCreatedAt(LocalDateTime.now());

        BigDecimal total = BigDecimal.ZERO;
        for (OrderItemRequest itemRequest : request.items()) {
            OrderItem item = orderMapper.toEntity(itemRequest, products.get(itemRequest.productId()));
            order.addItem(item);
            total = total.add(item.getPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
        }
        order.setTotalPrice(total);
        return order;
    }

    /**
     * Компенсация: снимает уже созданные резервы в обратном порядке.
     * Ошибка снятия одного резерва не должна мешать снять остальные и не подменяет исходную ошибку.
     */
    private void releaseAll(List<InventoryReserveRequest> reserved) {
        for (int i = reserved.size() - 1; i >= 0; i--) {
            InventoryReserveRequest request = reserved.get(i);
            try {
                inventoryClient.release(request);
                log.info("Резерв снят: {}", request);
            } catch (Exception e) {
                log.error("Не удалось снять резерв {} — требуется ручная проверка склада", request, e);
            }
        }
    }
}
