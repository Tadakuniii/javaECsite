package com.example.demo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/products/{productId}/reviews")
public class ProductReviewController {
    private static final int PAGE_SIZE = 10;
    private final ProductReviewRepository reviews;
    private final ProductRepository products;
    private final CustomerRepository customers;
    private final Clock clock;

    public ProductReviewController(ProductReviewRepository reviews, ProductRepository products,
                                   CustomerRepository customers, Clock clock) {
        this.reviews = reviews;
        this.products = products;
        this.customers = customers;
        this.clock = clock;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ReviewPage list(@PathVariable long productId,
                           @RequestParam(required = false) Long beforeId, Principal principal) {
        findAvailableProduct(productId);
        List<ReviewResponse> page = reviews.findByProductIdAndIdLessThanOrderByIdDesc(
                        productId, beforeId == null ? Long.MAX_VALUE : beforeId, PageRequest.of(0, PAGE_SIZE + 1))
                .stream()
                .map(review -> ReviewResponse.from(review, principal.getName()))
                .toList();
        boolean hasMore = page.size() > PAGE_SIZE;
        return new ReviewPage(hasMore ? page.subList(0, PAGE_SIZE) : page,
                hasMore ? page.get(PAGE_SIZE - 1).id() : null,
                reviews.existsByProductIdAndCustomerCustomerId(productId, principal.getName()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ReviewResponse post(@PathVariable long productId, @Valid @RequestBody ReviewInput input,
                               Principal principal) {
        // 同じユーザーによる同時投稿を直列化してから既存レビューを確認する。
        Customer customer = customers.findByIdForCartUpdate(principal.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        Product product = findAvailableProduct(productId);
        if (reviews.existsByProductIdAndCustomerCustomerId(productId, customer.getCustomerId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "この商品には投稿済みです");
        }
        ProductReview review = reviews.save(new ProductReview(product, customer, input.rating(),
                input.comment().strip(), LocalDateTime.now(clock)));
        return ReviewResponse.from(review, customer.getCustomerId());
    }

    private Product findAvailableProduct(long productId) {
        return products.findById(productId).filter(Product::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "商品が見つかりません"));
    }

    public record ReviewInput(@Min(1) @Max(5) int rating, @NotBlank @Size(max = 1000) String comment) {}

    public record ReviewPage(List<ReviewResponse> reviews, Long nextBeforeId, boolean alreadyPosted) {}

    public record ReviewResponse(long id, String authorName, int rating, String comment,
                                 LocalDateTime createdAt, boolean ownReview) {
        static ReviewResponse from(ProductReview review, String viewerId) {
            Customer author = review.getCustomer();
            return new ReviewResponse(review.getId(), author.getCustomerName(), review.getRating(),
                    review.getComment(), review.getCreatedAt(), author.getCustomerId().equals(viewerId));
        }
    }
}
