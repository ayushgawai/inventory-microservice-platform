package com.inventory.unit.service;

import com.inventory.dto.request.CreateProductRequest;
import com.inventory.dto.response.ProductResponse;
import com.inventory.entity.Product;
import com.inventory.exception.DuplicateRequestException;
import com.inventory.exception.NotFoundException;
import com.inventory.repository.ProductRepository;
import com.inventory.service.ProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    private ProductService productService;

    @BeforeEach
    void setUp() {
        productService = new ProductService(productRepository);
    }

    @Test
    void createProduct_success() {
        CreateProductRequest req = new CreateProductRequest();
        req.setSku("NEW-SKU");
        req.setName("New Product");
        req.setDescription("Desc");
        req.setPrice(new BigDecimal("19.99"));
        req.setCategory("Cat");

        when(productRepository.existsBySku("NEW-SKU")).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(i -> {
            Product p = (Product) i.getArgument(0);
            p.setId(java.util.UUID.randomUUID());
            return p;
        });

        ProductResponse response = productService.createProduct(req);
        assertThat(response).isNotNull();
        assertThat(response.getSku()).isEqualTo("NEW-SKU");
    }

    @Test
    void createProduct_duplicateSku() {
        CreateProductRequest req = new CreateProductRequest();
        req.setSku("EXISTING");
        req.setName("Test");
        req.setPrice(BigDecimal.TEN);
        when(productRepository.existsBySku("EXISTING")).thenReturn(true);

        assertThatThrownBy(() -> productService.createProduct(req))
            .isInstanceOf(DuplicateRequestException.class);
    }

    @Test
    void updateProduct_success() {
        UUID id = java.util.UUID.randomUUID();
        Product existing = Product.builder().id(id).sku("OLD").name("Old").price(BigDecimal.TEN).build();
        CreateProductRequest req = new CreateProductRequest();
        req.setSku("NEW-SKU");
        req.setName("New");
        req.setDescription("D");
        req.setPrice(new BigDecimal("25.00"));
        req.setCategory("C");

        when(productRepository.findById(id)).thenReturn(Optional.of(existing));
        when(productRepository.existsBySku("NEW-SKU")).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(i -> i.getArgument(0));

        ProductResponse response = productService.updateProduct(id, req);
        assertThat(response.getSku()).isEqualTo("NEW-SKU");
    }

    @Test
    void updateProduct_notFound() {
        UUID id = java.util.UUID.randomUUID();
        when(productRepository.findById(id)).thenReturn(Optional.empty());
        CreateProductRequest req = new CreateProductRequest();
        req.setSku("X");
        req.setName("Y");
        req.setPrice(BigDecimal.TEN);

        assertThatThrownBy(() -> productService.updateProduct(id, req))
            .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getProduct_success() {
        UUID id = java.util.UUID.randomUUID();
        Product product = Product.builder().id(id).sku("S").name("N").price(BigDecimal.TEN).build();
        when(productRepository.findById(id)).thenReturn(Optional.of(product));

        ProductResponse response = productService.getProduct(id);
        assertThat(response).isNotNull();
        assertThat(response.getSku()).isEqualTo("S");
    }

    @Test
    void deleteProduct_success() {
        UUID id = java.util.UUID.randomUUID();
        when(productRepository.existsById(id)).thenReturn(true);
        doNothing().when(productRepository).deleteById(id);

        productService.deleteProduct(id);
        verify(productRepository).deleteById(id);
    }

    @Test
    void listProducts_paginated() {
        Product p = Product.builder().id(java.util.UUID.randomUUID()).sku("S").name("N").price(BigDecimal.TEN).build();
        org.springframework.data.domain.Page<Product> page = new org.springframework.data.domain.PageImpl<>(List.of(p));
        when(productRepository.findAll(any(Pageable.class))).thenReturn(page);

        var result = productService.listProducts(org.springframework.data.domain.PageRequest.of(0, 10));
        assertThat(result).hasSize(1);
    }
}
