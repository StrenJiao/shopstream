package hu.unimiskolc.dwa.shopstream.searchservice.document;

import hu.unimiskolc.dwa.shopstream.common.events.ProductEvent;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;
import org.springframework.data.elasticsearch.annotations.Setting;

/**
 * Explicit Elasticsearch mapping required by the project:
 * name/description text, category keyword, price double, stock integer.
 */
@Document(indexName = "products", createIndex = true)
@Setting(shards = 1, replicas = 0)
public class ProductDocument {

    @Id
    @Field(type = FieldType.Keyword)
    private String id;

    @Field(type = FieldType.Text)
    private String name;

    @Field(type = FieldType.Text)
    private String description;

    @Field(type = FieldType.Keyword)
    private String category;

    @Field(type = FieldType.Double)
    private Double price;

    @Field(type = FieldType.Integer)
    private Integer stock;

    public ProductDocument() {
        // for Spring Data Elasticsearch
    }

    public static ProductDocument from(ProductEvent event) {
        ProductDocument document = new ProductDocument();
        document.id = String.valueOf(event.productId());
        document.name = event.name();
        document.description = event.description();
        document.category = event.category();
        document.price = event.price() == null ? null : event.price().doubleValue();
        document.stock = event.stock();
        return document;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public Double getPrice() {
        return price;
    }

    public void setPrice(Double price) {
        this.price = price;
    }

    public Integer getStock() {
        return stock;
    }

    public void setStock(Integer stock) {
        this.stock = stock;
    }
}
