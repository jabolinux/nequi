package com.nequi.franchises.domain.view;

import java.util.List;

/** Full franchise: its branches and, inside each branch, its products. */
public record FranchiseDetailView(FranchiseView franchise, List<BranchWithProductsView> branches) {

    /** A branch together with the products it offers. */
    public record BranchWithProductsView(BranchView branch, List<ProductView> products) {
    }
}
