package com.nequi.franchises.domain.entity;

import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/** Row of the single table that represents a franchise. */
@DynamoDbBean
public class FranchiseItem {

    private String pk;
    private String sk;
    private String type;
    private String franchiseId;
    private String name;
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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

    /** Builds the row for a franchise, deriving its keys from the identifier. */
    public static FranchiseItem of(String franchiseId, String name, String timestamp) {
        FranchiseItem item = new FranchiseItem();
        item.setPk(ItemKeys.franchisePk(franchiseId));
        item.setSk(ItemKeys.franchiseSk(franchiseId));
        item.setType(ItemTypes.FRANCHISE);
        item.setFranchiseId(franchiseId);
        item.setName(name);
        item.setCreatedAt(timestamp);
        item.setUpdatedAt(timestamp);
        return item;
    }

    /** Partial row for conditional updates: keys plus the attributes to change. */
    public static FranchiseItem patch(String franchiseId) {
        FranchiseItem item = new FranchiseItem();
        item.setPk(ItemKeys.franchisePk(franchiseId));
        item.setSk(ItemKeys.franchiseSk(franchiseId));
        item.setType(ItemTypes.FRANCHISE);
        item.setFranchiseId(franchiseId);
        return item;
    }
}
