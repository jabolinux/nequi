package com.nequi.franchises.domain.entity;

import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/** Row of the single table that represents a branch of a franchise. */
@DynamoDbBean
public class BranchItem {

    private String pk;
    private String sk;
    private String type;
    private String franchiseId;
    private String branchId;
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

    public String getBranchId() {
        return branchId;
    }

    public void setBranchId(String branchId) {
        this.branchId = branchId;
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

    /** Builds the row for a branch, deriving its keys from franchise and branch identifiers. */
    public static BranchItem of(String franchiseId, String branchId, String name, String timestamp) {
        BranchItem item = new BranchItem();
        item.setPk(ItemKeys.franchisePk(franchiseId));
        item.setSk(ItemKeys.branchSk(branchId));
        item.setType(ItemTypes.BRANCH);
        item.setFranchiseId(franchiseId);
        item.setBranchId(branchId);
        item.setName(name);
        item.setCreatedAt(timestamp);
        item.setUpdatedAt(timestamp);
        return item;
    }

    /** Partial row for conditional updates: keys plus the attributes to change. */
    public static BranchItem patch(String franchiseId, String branchId) {
        BranchItem item = new BranchItem();
        item.setPk(ItemKeys.franchisePk(franchiseId));
        item.setSk(ItemKeys.branchSk(branchId));
        item.setType(ItemTypes.BRANCH);
        item.setFranchiseId(franchiseId);
        item.setBranchId(branchId);
        return item;
    }
}
