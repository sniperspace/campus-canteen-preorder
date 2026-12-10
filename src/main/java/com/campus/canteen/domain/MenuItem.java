package com.campus.canteen.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "menu_item")
public class MenuItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(length = 200)
    private String description;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "category_id")
    private Category category;

    @Column(nullable = false)
    private boolean available = true;

    @Column(nullable = false)
    private int stockCount = 0;

    @Column(nullable = false)
    private boolean veg = false;

    @Column(nullable = false)
    private int prepMinutes = 5;

    @Version
    private long version;

    public MenuItem() {}

    public MenuItem(String name, String description, java.math.BigDecimal price,
                    boolean veg, int stockCount) {
        this.name = name;
        this.description = description;
        this.price = price;
        this.veg = veg;
        this.stockCount = stockCount;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String n) { this.name = n; }
    public String getDescription() { return description; }
    public void setDescription(String d) { this.description = d; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal p) { this.price = p; }
    public Category getCategory() { return category; }
    public void setCategory(Category c) { this.category = c; }
    public boolean isAvailable() { return available; }
    public void setAvailable(boolean a) { this.available = a; }
    public int getStockCount() { return stockCount; }
    public void setStockCount(int s) { this.stockCount = s; }
    public boolean isVeg() { return veg; }
    public void setVeg(boolean v) { this.veg = v; }
    public int getPrepMinutes() { return prepMinutes; }
    public void setPrepMinutes(int m) { this.prepMinutes = m; }
}
