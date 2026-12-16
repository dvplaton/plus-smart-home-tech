package ru.yandex.practicum.inventory.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.yandex.practicum.inventory.dto.InventoryDto;
import ru.yandex.practicum.inventory.dto.ReserveRequest;
import ru.yandex.practicum.inventory.dto.ReserveResponse;
import ru.yandex.practicum.inventory.dto.UpdateInventoryRequest;
import ru.yandex.practicum.inventory.entity.InventoryItem;
import ru.yandex.practicum.inventory.exception.InsufficientStockException;
import ru.yandex.practicum.inventory.exception.NotFoundException;
import ru.yandex.practicum.inventory.mapper.InventoryMapper;
import ru.yandex.practicum.inventory.repository.InventoryRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final InventoryMapper inventoryMapper;

    @Transactional(readOnly = true)
    public List<InventoryDto> getAll() {
        return inventoryRepository.findAll().stream().map(inventoryMapper::toDto).toList();
    }

    @Transactional(readOnly = true)
    public InventoryDto getByProductId(Long productId) {
        return inventoryMapper.toDto(find(productId));
    }

    @Transactional
    public InventoryDto create(UpdateInventoryRequest request) {
        if (inventoryRepository.existsByProductId(request.productId())) {
            throw new IllegalStateException(
                    "Складская запись для товара уже существует: productId=" + request.productId());
        }
        InventoryItem item = new InventoryItem();
        item.setProductId(request.productId());
        item.setQuantity(request.quantity());
        item.setReservedQuantity(0);
        return inventoryMapper.toDto(inventoryRepository.save(item));
    }

    @Transactional
    public InventoryDto update(UpdateInventoryRequest request) {
        InventoryItem item = find(request.productId());
        if (request.quantity() < item.getReservedQuantity()) {
            throw new IllegalArgumentException(
                    "Общее количество не может быть меньше зарезервированного: " + item.getReservedQuantity());
        }
        item.setQuantity(request.quantity());
        return inventoryMapper.toDto(inventoryRepository.save(item));
    }

    @Transactional
    public ReserveResponse reserve(ReserveRequest request) {
        InventoryItem item = find(request.productId());
        if (item.getAvailableQuantity() < request.quantity()) {
            throw new InsufficientStockException(String.format(
                    "Недостаточно товара productId=%d: запрошено %d, доступно %d",
                    request.productId(), request.quantity(), item.getAvailableQuantity()));
        }
        item.setReservedQuantity(item.getReservedQuantity() + request.quantity());
        inventoryRepository.save(item);
        return new ReserveResponse(true, item.getAvailableQuantity(), "Товар успешно зарезервирован");
    }

    /**
     * Снимает ранее созданный резерв (компенсация сценария заказа).
     */
    @Transactional
    public ReserveResponse release(ReserveRequest request) {
        InventoryItem item = find(request.productId());
        if (item.getReservedQuantity() < request.quantity()) {
            throw new IllegalArgumentException(String.format(
                    "Нельзя снять резерв productId=%d: запрошено %d, зарезервировано %d",
                    request.productId(), request.quantity(), item.getReservedQuantity()));
        }
        item.setReservedQuantity(item.getReservedQuantity() - request.quantity());
        inventoryRepository.save(item);
        return new ReserveResponse(true, item.getAvailableQuantity(), "Резерв успешно снят");
    }

    private InventoryItem find(Long productId) {
        return inventoryRepository.findByProductId(productId)
                .orElseThrow(() -> new NotFoundException(
                        "Складская запись не найдена: productId=" + productId));
    }
}
