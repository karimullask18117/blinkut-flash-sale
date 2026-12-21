package com.blinkut.inventory.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "inventory_items", uniqueConstraints = @UniqueConstraint(columnNames = {"storeId", "productId"}))
public class InventoryItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String storeId;
    private String productId;
    private int availableStock;
    private int reservedStock;
    @Version private long version;

    public InventoryItem() {}
    public InventoryItem(String storeId, String productId, int availableStock) {
        this.storeId = storeId; this.productId = productId; this.availableStock = availableStock; this.reservedStock = 0;
    }
    public Long getId() { return id; }
    public String getStoreId() { return storeId; }
    public String getProductId() { return productId; }
    public int getAvailableStock() { return availableStock; }
    public void setAvailableStock(int availableStock) { this.availableStock = availableStock; }
    public int getReservedStock() { return reservedStock; }
    public void setReservedStock(int reservedStock) { this.reservedStock = reservedStock; }
}
