package com.nequi.franchises.domain.entity;

import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * Row of the single table that represents a product offered by a branch.
 *
 * <p>{@code stock} is a {@link Long} rather than a primitive so that partial
 * updates (patch with {@code ignoreNulls}) only write the attributes that were
 * actually set.
 */
@DynamoDbBean
public class ProductItem {

    private String pk;
    private String sk;
    private String type;
    private String franchiseId;
    private String branchId;
    private String productId;
    private String name;
    private Long stock;
    private String createdAt;
    private String updatedAt;

    @DynamoDbPartitionKey
    public String getPk() {
        return pk;
    }

    public void setPk(String pk) {
        this.pk = pk;
    }

    @DynamoDbSortKey
    public String getSk() {
        return sk;
    }

    public void setSk(String sk) {
        this.sk = sk;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getFranchiseId() {
        return franchiseId;
    }

    public void setFranchiseId(String franchiseId) {
        this.franchiseId = franchiseId;
    }

    public String getBranchId() {
        return branchId;
    }

    public void setBranchId(String branchId) {
        this.branchId = branchId;
    }

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        this.productId = productId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Long getStock() {
        return stock;
    }

    public void setStock(Long stock) {
        this.stock = stock;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }

    /** Builds the row for a product, deriving its keys from franchise and branch identifiers. */
    public static ProductItem of(String franchiseId, String branchId, String productId,
                                 String name, long stock, String timestamp) {
        ProductItem item = new ProductItem();
        item.setPk(ItemKeys.franchisePk(franchiseId));
        item.setSk(ItemKeys.productSk(branchId, productId));
        item.setType(ItemTypes.PRODUCT);
        item.setFranchiseId(franchiseId);
        item.setBranchId(branchId);
        item.setProductId(productId);
        item.setName(name);
        item.setStock(stock);
        item.setCreatedAt(timestamp);
        item.setUpdatedAt(timestamp);
        return item;
    }

    /**
     * Partial row used by conditional updates: only the attributes that are set
     * here are written back to DynamoDB. Identifying attributes are included so
     * the row stays self describing and error messages can name the product.
     */
    public static ProductItem patch(String franchiseId, String branchId, String productId) {
        ProductItem item = new ProductItem();
        item.setPk(ItemKeys.franchisePk(franchiseId));
        item.setSk(ItemKeys.productSk(branchId, productId));
        item.setType(ItemTypes.PRODUCT);
        item.setFranchiseId(franchiseId);
        item.setBranchId(branchId);
        item.setProductId(productId);
        return item;
    }
}
