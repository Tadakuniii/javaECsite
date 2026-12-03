package com.example.demo;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Column;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.ColumnDefault;

@Entity
@Table(name = "customers")
@Getter
@Setter
public class Customer {

    @Id
    @Column(length = 64)
    private String customerId;
    @Column(nullable = false)
    private String customerPassword;
    @Column(nullable = false, length = 100)
    private String customerName;
    @Column(unique = true, length = 255)
    private String email;
    @Column(nullable = false)
    private boolean administrator = false;
    @ColumnDefault("CURRENT_TIMESTAMP(6)")
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Customer() {}

    public Customer(String customerId, String customerPassword, String customerName) {
        this.customerId = customerId;
        this.customerPassword = customerPassword;
        this.customerName = customerName;
    }

    @PrePersist
    void recordCreationTime() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
