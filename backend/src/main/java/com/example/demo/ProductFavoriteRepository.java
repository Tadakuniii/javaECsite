package com.example.demo;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductFavoriteRepository extends JpaRepository<ProductFavorite, Long> {
    @Query("select favorite.product.id from ProductFavorite favorite where favorite.customer.customerId = :customerId")
    List<Long> findProductIdsByCustomer(@Param("customerId") String customerId);

    Optional<ProductFavorite> findByCustomerCustomerIdAndProductId(String customerId, long productId);
}
