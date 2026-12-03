package com.example.demo;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductReviewRepository extends JpaRepository<ProductReview, Long> {
    @EntityGraph(attributePaths = "customer")
    List<ProductReview> findByProductIdAndIdLessThanOrderByIdDesc(long productId, long beforeId, Pageable limit);

    boolean existsByProductIdAndCustomerCustomerId(long productId, String customerId);
}
