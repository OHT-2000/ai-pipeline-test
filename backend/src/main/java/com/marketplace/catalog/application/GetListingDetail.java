package com.marketplace.catalog.application;

import com.marketplace.catalog.domain.ListingDetail;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ErrorCodes;
import com.marketplace.platform.error.Result;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class GetListingDetail {

    private final CatalogRepository repository;
    private final CatalogAssembler assembler;

    public GetListingDetail(CatalogRepository repository, CatalogAssembler assembler) {
        this.repository = repository;
        this.assembler = assembler;
    }

    /** {@code caller} is null for anonymous visitors (Q-002): both action flags stay false. */
    public Result<ListingDetail> handle(UUID id, AuthenticatedUser caller) {
        Optional<ListingRow> row = repository.findVisibleById(id);
        if (row.isEmpty()) {
            return Result.err(DomainError.of(ErrorCodes.NOT_FOUND, "The listing does not exist"));
        }
        return Result.ok(assembler.detail(row.get(), repository.imageKeys(id), caller));
    }
}
