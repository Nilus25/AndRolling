package com.imdbselector.domain.model;

import com.imdbselector.domain.valueobject.CatalogText;
import com.imdbselector.domain.valueobject.StudioId;
import com.imdbselector.domain.valueobject.StudioKind;

import java.util.Objects;

public record Studio(
        StudioId id,
        long tmdbCompanyId,
        StudioKind kind,
        String name,
        String logoPath
) {
    public Studio {
        Objects.requireNonNull(id, "StudioId must not be null");
        CatalogText.requirePositive(tmdbCompanyId, "tmdbCompanyId");
        Objects.requireNonNull(kind, "StudioKind must not be null");
        name = CatalogText.requireText(name, CatalogText.MAX_NAME_LENGTH, "studio name");
        logoPath = CatalogText.trimToNull(logoPath, CatalogText.MAX_PATH_LENGTH);
    }

    public static Studio discovered(long tmdbCompanyId, StudioKind kind, String name, String logoPath) {
        return new Studio(StudioId.random(), tmdbCompanyId, kind, name, logoPath);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Studio that)) {
            return false;
        }
        return this.tmdbCompanyId == that.tmdbCompanyId && this.kind == that.kind;
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, tmdbCompanyId);
    }
}
