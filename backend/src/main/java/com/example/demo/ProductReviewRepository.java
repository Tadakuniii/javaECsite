package com.example.demo;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ProductReviewRepository extends JpaRepository<ProductReview, Long> {
    @EntityGraph(attributePaths = "customer")
    List<ProductReview> findByProductIdAndIdLessThanOrderByIdDesc(long productId, long beforeId, Pageable limit);

    boolean existsByProductIdAndCustomerCustomerId(long productId, String customerId);

    @Query("""
            select review.product.id as productId, avg(review.rating) as averageRating, count(review) as reviewCount
            from ProductReview review where review.product.active = true group by review.product.id
            """)
    List<RatingSummary> summarizeAvailableProducts();

    interface RatingSummary {
        Long getProductId();
        double getAverageRating();
        long getReviewCount();
    }
}
