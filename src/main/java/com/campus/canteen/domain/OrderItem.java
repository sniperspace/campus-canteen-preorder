package com.campus.canteen.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "order_item")
public class OrderItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "order_id")
    private FoodOrder order;

    @Column(nullable = false)
    private Long menuItemId;

    // Snapshot fields: a later price change must not rewrite old bills
    @Column(nullable = false, length = 80)
    private String nameSnapshot;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPriceSnapshot;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal lineTotal;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public FoodOrder getOrder() { return order; }
    public void setOrder(FoodOrder o) { this.order = o; }
    public Long getMenuItemId() { return menuItemId; }
    public void setMenuItemId(Long id) { this.menuItemId = id; }
    public String getNameSnapshot() { return nameSnapshot; }
    public void setNameSnapshot(String n) { this.nameSnapshot = n; }
    public BigDecimal getUnitPriceSnapshot() { return unitPriceSnapshot; }
    public void setUnitPriceSnapshot(BigDecimal p) { this.unitPriceSnapshot = p; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int q) { this.quantity = q; }
    public BigDecimal getLineTotal() { return lineTotal; }
    public void setLineTotal(BigDecimal t) { this.lineTotal = t; }
}
