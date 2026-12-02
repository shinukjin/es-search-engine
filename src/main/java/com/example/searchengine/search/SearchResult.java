package com.example.searchengine.search;

import java.util.List;

public record SearchResult(String query, long total, long tookMs, List<ProductDocument> items) {
}
