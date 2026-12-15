package com.nequi.franchises.domain.entity;

/**
 * Key layout of the single-table design.
 *
 * <p>Every aggregate member lives in the same DynamoDB table and shares the
 * partition key of its franchise, so one query reads a whole franchise:
 *
 * <pre>
 *   pk = "FRANCHISE#{franchiseId}"
 *   sk = "FRANCHISE#{franchiseId}"                      -&gt; the franchise itself
 *   sk = "BRANCH#{branchId}"                            -&gt; one branch
 *   sk = "PRODUCT#{branchId}#{productId}"               -&gt; one product
 * </pre>
 *
 * <p>Branch and product sort keys use distinct literal prefixes, therefore a
 * {@code begins_with} on {@code BRANCH#} or {@code PRODUCT#} selects exactly
 * one entity type without needing a filter expression.
 */
public final class ItemKeys {

    public static final String FRANCHISE_PREFIX = "FRANCHISE#";
    public static final String BRANCH_PREFIX = "BRANCH#";
    public static final String PRODUCT_PREFIX = "PRODUCT#";

    private ItemKeys() {
    }

    /** Partition key shared by a franchise and all of its branches and products. */
    public static String franchisePk(String franchiseId) {
        return FRANCHISE_PREFIX + franchiseId;
    }

    /** Sort key of the franchise record itself. */
    public static String franchiseSk(String franchiseId) {
        return FRANCHISE_PREFIX + franchiseId;
    }

    /** Sort key of a branch, unique inside its franchise. */
    public static String branchSk(String branchId) {
        return BRANCH_PREFIX + branchId;
    }

    /** Sort key of a product, namespaced by branch so branches never collide. */
    public static String productSk(String branchId, String productId) {
        return PRODUCT_PREFIX + branchId + "#" + productId;
    }

    /** Sort key prefix that matches every product of one branch. */
    public static String productSkPrefix(String branchId) {
        return PRODUCT_PREFIX + branchId + "#";
    }

    /** Sort key prefix that matches every product of a franchise. */
    public static String productSkFranchisePrefix() {
        return PRODUCT_PREFIX;
    }
}
