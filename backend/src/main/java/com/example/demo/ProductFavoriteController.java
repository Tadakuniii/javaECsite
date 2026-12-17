package com.example.demo;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/favorites")
public class ProductFavoriteController {
    private final ProductFavoriteRepository favorites;
    private final CustomerRepository customers;
    private final ProductRepository products;

    public ProductFavoriteController(ProductFavoriteRepository favorites, CustomerRepository customers,
                                     ProductRepository products) {
        this.favorites = favorites;
        this.customers = customers;
        this.products = products;
    }

    @GetMapping
    public List<Long> list(Principal principal) {
        return favorites.findProductIdsByCustomer(principal.getName());
    }

    @PostMapping("/{productId}")
    @Transactional
    public Map<String, String> update(@PathVariable long productId, @RequestParam boolean favorite,
                                      Principal principal) {
        Customer customer = customers.findByIdForCartUpdate(principal.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        var existing = favorites.findByCustomerCustomerIdAndProductId(customer.getCustomerId(), productId);
        if (!favorite) {
            existing.ifPresent(favorites::delete);
        } else if (existing.isEmpty()) {
            Product product = products.findById(productId).filter(Product::isActive)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "商品が見つかりません"));
            favorites.save(new ProductFavorite(customer, product));
        }
        return Map.of("status", "SUCCESS");
    }
}
