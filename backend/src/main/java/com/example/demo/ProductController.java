package com.example.demo;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final ProductRepository products;
    private final ProductReviewRepository reviews;

    public ProductController(ProductRepository products, ProductReviewRepository reviews) {
        this.products = products;
        this.reviews = reviews;
    }

    /** 販売中の商品だけを登録順で返す。 */
    @GetMapping
    public Map<String, Object> getAvailableProducts() {
        var ratingsByProduct = reviews.summarizeAvailableProducts().stream()
                .collect(Collectors.toMap(ProductReviewRepository.RatingSummary::getProductId, Function.identity()));
        var availableProducts = products.findAllByActiveTrueOrderById().stream()
                .map(product -> ProductResponse.from(product, ratingsByProduct.get(product.getId()))).toList();
        return Map.of("status", "SUCCESS", "products", availableProducts);
    }
}
