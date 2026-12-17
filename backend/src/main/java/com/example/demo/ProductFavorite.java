package com.example.demo;

import jakarta.persistence.*;

@Entity
@Table(name = "product_favorites", uniqueConstraints = @UniqueConstraint(
        name = "uk_product_favorite_customer_product", columnNames = {"customer_id", "product_id"}))
public class ProductFavorite {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    protected ProductFavorite() {}

    ProductFavorite(Customer customer, Product product) {
        this.customer = customer;
        this.product = product;
    }
}
