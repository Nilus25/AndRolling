package com.imdbselector.domain.valueobject;

public record FranchisePlacement(long franchiseTmdbId, Integer partNumber) {
    public FranchisePlacement {
        CatalogText.requirePositive(franchiseTmdbId, "franchiseTmdbId");
        if (partNumber != null && partNumber <= 0) {
            partNumber = null;
        }
    }

    public static FranchisePlacement ofNullable(Long franchiseTmdbId, Integer partNumber) {
        if (franchiseTmdbId == null || franchiseTmdbId <= 0) {
            return null;
        }
        return new FranchisePlacement(franchiseTmdbId, partNumber);
    }
}
