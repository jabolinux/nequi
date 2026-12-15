package com.nequi.franchises.domain.view;

/**
 * Best seller of one branch: the product with the highest stock, tagged with the
 * branch it belongs to, as required to answer "which product has the most stock
 * per branch for a given franchise".
 *
 * @param branchId    branch the product belongs to
 * @param branchName  human readable branch name
 * @param productId   identifier of the winning product
 * @param productName name of the winning product
 * @param stock       stock of the winning product
 */
public record TopStockProductView(String branchId,
                                  String branchName,
                                  String productId,
                                  String productName,
                                  long stock) {
}
