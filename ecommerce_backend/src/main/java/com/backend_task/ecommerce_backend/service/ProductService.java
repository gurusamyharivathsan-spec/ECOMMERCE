package com.backend_task.ecommerce_backend.service;

import com.backend_task.ecommerce_backend.model.Product;
import com.backend_task.ecommerce_backend.repository.ProductRepository;
import com.backend_task.ecommerce_backend.search.ProductSearch;
import com.backend_task.ecommerce_backend.search.ProductSearchRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class ProductService {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductSearchRepository productSearchRepository;

    public Product addProduct(Product product) {
        Product savedProduct = productRepository.save(product);
        indexProduct(savedProduct);
        return savedProduct;
    }

    public void addMultipleProducts(List<Product> products) {
        List<Product> savedProducts = productRepository.saveAll(products);

        List<ProductSearch> searchDocs = savedProducts.stream().map(p -> {
            ProductSearch ps = new ProductSearch();
            ps.setId(p.getProductId());
            ps.setName(p.getName());
            ps.setMrp(p.getMrp());
            ps.setDiscountedPrice(p.getDiscountedPrice());
            ps.setQuantity(p.getQuantity());
            if (p.getCategory() != null) {
                ps.setCategory(p.getCategory().getName());
            } else {
                ps.setCategory("Uncategorized");
            }
            return ps;
        }).collect(Collectors.toList());

        productSearchRepository.saveAll(searchDocs);
        System.out.println("✅ Added and indexed " + searchDocs.size() + " products in Elasticsearch.");
    }

    public Page<Product> getAllProducts(Pageable pageable) {
        return productRepository.findAll(pageable);
    }
    public Page<Product> getProductsByCategory(Long categoryId, Pageable pageable) {
        return productRepository.findByCategoryCategoryId(categoryId, pageable);
    }
    public void reindexAllProducts() {
        List<Product> allProducts = productRepository.findAll();

        List<ProductSearch> searchDocs = allProducts.stream().map(p -> {
            ProductSearch ps = new ProductSearch();
            ps.setId(p.getProductId());
            ps.setName(p.getName());
            ps.setMrp(p.getMrp());
            ps.setDiscountedPrice(p.getDiscountedPrice());
            ps.setQuantity(p.getQuantity());
            if (p.getCategory() != null) {
                ps.setCategory(p.getCategory().getName());
            } else {
                ps.setCategory("Uncategorized");
            }
            return ps;
        }).collect(Collectors.toList());

        productSearchRepository.deleteAll();
        productSearchRepository.saveAll(searchDocs);
        System.out.println("🔄 Reindexed " + searchDocs.size() + " products in Elasticsearch.");
    }

    private void indexProduct(Product product) {
        ProductSearch ps = new ProductSearch();
        ps.setId(product.getProductId());
        ps.setName(product.getName());
        ps.setMrp(product.getMrp());
        ps.setDiscountedPrice(product.getDiscountedPrice());
        ps.setQuantity(product.getQuantity());
        if (product.getCategory() != null) {
            ps.setCategory(product.getCategory().getName());
        } else {
            ps.setCategory("Uncategorized");
        }

        productSearchRepository.save(ps);
        System.out.println("📦 Indexed product: " + product.getName());
    }
}
