package com.backend_task.ecommerce_backend.controller;

import co.elastic.clients.json.JsonData;
import com.backend_task.ecommerce_backend.search.ProductSearch;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "http://localhost:3000")
public class SearchController {
    private boolean shouldUseFuzziness(String term) {
        return term.length() > 3;
    }

    @Autowired
    private ElasticsearchOperations elasticsearchOperations;
    private List<String> mapKeywordToCategories(String keyword) {
        keyword = keyword.toLowerCase();
        List<String> categories = new ArrayList<>();

        switch (keyword) {
            case "phone":
            case "phones":
            case "mobile":
            case "mobiles":
                categories.add("Smartphones");
                break;

            case "laptop":
            case "laptops":
            case "tablet":
            case "tablets":
                categories.add("Laptops & Tablets");
                break;

            case "toy":
            case "toys":
                categories.add("Educational Toys");
                categories.add("Outdoor Toys");
                break;

            case "men":
            case "mens":
            case "men's":
                categories.add("Men’s Casual Wear");
                categories.add("Men’s Footwear");
                categories.add("Men’s Formal Wear");
                break;

            case "women":
            case "womens":
            case "women's":
                categories.add("Women’s Ethnic Wear");
                categories.add("Women’s Western Wear");
                categories.add("Women’s Footwear");
                break;

            case "kitchen":
            case "cookware":
                categories.add("Cookware & Utensils");
                categories.add("Kitchen Appliances");
                break;

            case "home":
            case "appliance":
            case "appliances":
                categories.add("Home Appliances");
                break;

            case "cleaning":
                categories.add("Cleaning Essentials");
                break;

            case "audio":
            case "headphone":
            case "headphones":
                categories.add("Headphones & Audio");
                break;

            default:
                break;
        }

        return categories;
    }
    private List<String> expandNameSynonyms(String keyword) {
        keyword = keyword.toLowerCase();
        List<String> terms = new ArrayList<>();
        terms.add(keyword);

        switch (keyword) {
            case "laptop":
            case "laptops":
                terms.addAll(List.of("notebook", "notebooks", "chromebook", "macbook"));
                break;
            case "tablet":
            case "tablets":
            case "pad":
            case "pads":
                terms.addAll(List.of("ipad", "tab", "tabs"));
                break;
            case "phone":
            case "phones":
            case "mobile":
            case "mobiles":
                terms.addAll(List.of("smartphone", "smartphones", "cellphone"));
                break;
            case "shoe":
            case "shoes":
                terms.addAll(List.of("sneakers", "footwear"));
                break;
            case "watch":
            case "watches":
                terms.addAll(List.of("smartwatch", "wristwatch"));
                break;
            default:
                break;
        }

        return terms;
    }
    @GetMapping("/search")
    public List<ProductSearch> searchProducts(@RequestParam String q) {
        String lowerQ = q.toLowerCase();
        Double priceLimit = null;
        boolean isUnder = false, isAbove = false;

        var matcher = Pattern.compile("(\\d{3,6})").matcher(lowerQ);
        if (matcher.find()) {
            priceLimit = Double.parseDouble(matcher.group(1));
        }
        if (lowerQ.contains("under") || lowerQ.contains("below") || lowerQ.contains("less")) {
            isUnder = true;
        } else if (lowerQ.contains("above") || lowerQ.contains("over") || lowerQ.contains("greater")) {
            isAbove = true;
        }
        String keyword = lowerQ.replaceAll("(under|below|above|over|less|greater|\\d+)", "").trim();
        var queryBuilder = NativeQuery.builder();
        if (priceLimit != null) {
            final Double finalPriceLimit = priceLimit;
            if (isUnder) {
                queryBuilder.withFilter(f -> f.range(r -> r
                        .field("discountedPrice")
                        .lte(JsonData.of(finalPriceLimit))));
            } else if (isAbove) {
                queryBuilder.withFilter(f -> f.range(r -> r
                        .field("discountedPrice")
                        .gte(JsonData.of(finalPriceLimit))));
            }
        }
        if (!keyword.isEmpty()) {
            List<String> mappedCategories = mapKeywordToCategories(keyword);
            List<String> synonyms = expandNameSynonyms(keyword);

            queryBuilder.withQuery(qb -> qb.bool(b -> {
                if (!mappedCategories.isEmpty()) {
                    mappedCategories.forEach(cat -> b.must(s -> s
                            .term(t -> t
                                    .field("category.keyword")
                                    .value(cat)
                            )
                    ));
                }
                boolean isCompoundCategory = mappedCategories.stream()
                        .anyMatch(cat -> cat.contains("&") || cat.contains("/"));
                if (isCompoundCategory) {
                    b.must(bq -> bq.bool(inner -> {
                        synonyms.forEach(term -> inner.should(s -> {
                            if (term.length() > 3) {
                                // fuzzy for long words
                                s.match(m -> m
                                        .field("name")
                                        .query(term)
                                        .fuzziness("AUTO"));
                            } else {
                                // exact phrase for short words like "pan" or "fan"
                                s.matchPhrase(m -> m
                                        .field("name")
                                        .query(term));
                            }
                            return s;
                        }));
                        return inner.minimumShouldMatch("1");
                    }));
                } else {
                    b.should(bq -> bq.bool(inner -> {
                        synonyms.forEach(term -> inner.should(s -> {
                            if (term.length() > 3) {
                                s.match(m -> m
                                        .field("name")
                                        .query(term)
                                        .fuzziness("AUTO"));
                            } else {
                                s.matchPhrase(m -> m
                                        .field("name")
                                        .query(term));
                            }
                            return s;
                        }));
                        return inner.minimumShouldMatch("1");
                    }));
                }
                return b;
            }));
        }

        var searchQuery = queryBuilder.build();
        var searchHits = elasticsearchOperations.search(searchQuery, ProductSearch.class);
        return searchHits.stream()
                .map(SearchHit::getContent)
                .collect(Collectors.toList());
    }
}
