package com.marketplace.identity.api;

import com.marketplace.identity.application.RequestContext;
import jakarta.servlet.http.HttpServletRequest;

final class RequestContexts {

    private RequestContexts() {
    }

    static RequestContext of(HttpServletRequest request) {
        return new RequestContext(request.getRemoteAddr(), request.getHeader("User-Agent"));
    }
}
