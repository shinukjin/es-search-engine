package com.example.searchengine.search;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Mapping;
import org.springframework.data.elasticsearch.annotations.Setting;

/** 분석기/매핑은 resources/elasticsearch/*.json 에서 정의한다. */
@Document(indexName = ProductDocument.INDEX_NAME, createIndex = false)
@Setting(settingPath = "elasticsearch/product-settings.json")
@Mapping(mappingPath = "elasticsearch/product-mappings.json")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductDocument {

    public static final String INDEX_NAME = "products";

    @Id
    private String id;

    private String name;
    private String description;
    private String brand;
    private String category;
    private Long price;
}
