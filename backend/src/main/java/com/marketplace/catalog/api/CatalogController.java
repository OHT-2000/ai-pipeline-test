package com.marketplace.catalog.api;

import com.marketplace.catalog.application.CatalogPage;
import com.marketplace.catalog.application.GetBidHistory;
import com.marketplace.catalog.application.GetListingDetail;
import com.marketplace.catalog.application.SearchListings;
import com.marketplace.catalog.domain.BidView;
import com.marketplace.catalog.domain.ListingCard;
import com.marketplace.catalog.domain.ListingDetail;
import com.marketplace.identity.api.JwtAuthenticationFilter;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** FR-601…FR-608: public read-only catalog. A bearer token is optional and only affects the action flags. */
@RestController
@RequestMapping("/api/v1/catalog/listings")
public class CatalogController {

    private final SearchListings searchListings;
    private final GetListingDetail getListingDetail;
    private final GetBidHistory getBidHistory;
    private final ResultResponses responses;

    public CatalogController(SearchListings searchListings, GetListingDetail getListingDetail,
                             GetBidHistory getBidHistory, ResultResponses responses) {
        this.searchListings = searchListings;
        this.getListingDetail = getListingDetail;
        this.getBidHistory = getBidHistory;
        this.responses = responses;
    }

    @GetMapping
    public ResponseEntity<Object> list(@RequestParam(required = false) String query,
                                       @RequestParam(required = false) String category,
                                       @RequestParam(required = false) String saleMode,
                                       @RequestParam(required = false) String minPriceMinor,
                                       @RequestParam(required = false) String maxPriceMinor,
                                       @RequestParam(required = false) String sort,
                                       @RequestParam(required = false) String page,
                                       @RequestParam(required = false) String size,
                                       HttpServletRequest request) {
        Result<CatalogPage<ListingCard>> result = searchListings.handle(query, category, saleMode,
                minPriceMinor, maxPriceMinor, sort, page, size);
        return responses.toResponse(result, ResponseEntity::ok, request);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Object> detail(@PathVariable UUID id, HttpServletRequest request) {
        Result<ListingDetail> result = getListingDetail.handle(id, caller(request));
        return responses.toResponse(result, detail -> ResponseEntity.ok(ListingDetailView.from(detail)), request);
    }

    @GetMapping("/{id}/bids")
    public ResponseEntity<Object> bids(@PathVariable UUID id,
                                       @RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "20") int size,
                                       HttpServletRequest request) {
        Result<CatalogPage<BidView>> result = getBidHistory.handle(id, page, size);
        return responses.toResponse(result, ResponseEntity::ok, request);
    }

    private static AuthenticatedUser caller(HttpServletRequest request) {
        return (AuthenticatedUser) request.getAttribute(JwtAuthenticationFilter.PRINCIPAL_ATTRIBUTE);
    }
}
