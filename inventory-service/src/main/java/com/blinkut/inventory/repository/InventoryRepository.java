package com.blinkut.inventory.repository;

import com.blinkut.inventory.entity.InventoryItem;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<InventoryItem, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM InventoryItem i WHERE i.storeId = :storeId AND i.productId = :productId")
    Optional<InventoryItem> findForUpdate(String storeId, String productId);

    List<InventoryItem> findByProductIdAndAvailableStockGreaterThanOrderByAvailableStockDesc(String productId, int minStock);
}
