package com.campus.canteen.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "category", uniqueConstraints = @UniqueConstraint(columnNames = "name"))
public class Category {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(nullable = false)
    private int displayOrder = 0;

    public Category() {}
    public Category(String name, int displayOrder) { this.name = name; this.displayOrder = displayOrder; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String n) { this.name = n; }
    public int getDisplayOrder() { return displayOrder; }
    public void setDisplayOrder(int d) { this.displayOrder = d; }
}
