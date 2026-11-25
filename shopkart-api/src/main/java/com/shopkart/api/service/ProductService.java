package com.shopkart.api.service;

import com.shopkart.api.dto.common.PageResponse;
import com.shopkart.api.dto.product.ProductRequest;
import com.shopkart.api.dto.product.ProductResponse;
import com.shopkart.api.entity.Product;
import com.shopkart.api.exception.ConflictException;
import com.shopkart.api.exception.ResourceNotFoundException;
import com.shopkart.api.repository.ProductRepository;
import com.shopkart.api.util.DtoMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Product catalogue. Reads are public; create, update and deactivate are ADMIN-only
 * (enforced in ProductController with @PreAuthorize).
 */
@Service
@Transactional(readOnly = true)
public class ProductService {

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    /** Lists active products, optionally filtered by a case-insensitive name fragment. */
    public PageResponse<ProductResponse> findActive(String nameFilter, Pageable pageable) {
        Page<Product> page = StringUtils.hasText(nameFilter)
                ? productRepository.findByActiveTrueAndNameContainingIgnoreCase(nameFilter.trim(), pageable)
                : productRepository.findByActiveTrue(pageable);
        return PageResponse.from(page.map(DtoMapper::toProductResponse));
    }

    public ProductResponse findActiveById(Long id) {
        return productRepository.findByIdAndActiveTrue(id)
                .map(DtoMapper::toProductResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        if (productRepository.existsBySku(request.sku())) {
            throw new ConflictException("A product with SKU '%s' already exists".formatted(request.sku()));
        }
        Product product = new Product(request.sku(), request.name(), request.description(),
                request.price(), request.stockQuantity());
        return DtoMapper.toProductResponse(productRepository.save(product));
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));

        if (productRepository.existsBySkuAndIdNot(request.sku(), id)) {
            throw new ConflictException("A product with SKU '%s' already exists".formatted(request.sku()));
        }

        product.setSku(request.sku());
        product.setName(request.name());
        product.setDescription(request.description());
        product.setPrice(request.price());
        product.setStockQuantity(request.stockQuantity());
        // No save() needed: the entity is managed, so changes are flushed when the transaction commits.
        return DtoMapper.toProductResponse(product);
    }

    /**
     * Soft delete. The row stays so existing order items can still reference it,
     * but the product disappears from the catalogue and can't be ordered.
     */
    @Transactional
    public void deactivate(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", id));
        product.setActive(false);
    }
}
