package com.marketplace.access.api;

import com.marketplace.access.application.GrantRole;
import com.marketplace.access.application.ListUsers;
import com.marketplace.access.application.PageResult;
import com.marketplace.access.application.RevokeRole;
import com.marketplace.access.application.UserSummary;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import com.marketplace.platform.web.CorrelationIdFilter;
import com.marketplace.identity.api.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {

    private final ListUsers listUsers;
    private final GrantRole grantRole;
    private final RevokeRole revokeRole;
    private final ResultResponses responses;

    public AdminUserController(ListUsers listUsers, GrantRole grantRole, RevokeRole revokeRole,
                               ResultResponses responses) {
        this.listUsers = listUsers;
        this.grantRole = grantRole;
        this.revokeRole = revokeRole;
        this.responses = responses;
    }

    @GetMapping
    public ResponseEntity<Object> list(@CurrentUser AuthenticatedUser actor,
                                       @RequestParam(required = false) String query,
                                       @RequestParam(required = false) String role,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "20") int size,
                                       HttpServletRequest request) {
        Result<PageResult<UserSummary>> result = listUsers.handle(actor, query, role, status, page, size);
        return responses.toResponse(result, pageResult -> ResponseEntity.ok(new PageView<>(
                pageResult.items().stream().map(UserAdminView::from).toList(), pageResult.page(),
                pageResult.size(), pageResult.totalItems())), request);
    }

    @PostMapping("/{userId}/roles")
    public ResponseEntity<Object> grant(@CurrentUser AuthenticatedUser actor, @PathVariable UUID userId,
                                        @RequestBody GrantRoleRequest body, HttpServletRequest request) {
        Result<UserSummary> result = grantRole.handle(actor, userId, body.role(), CorrelationIdFilter.of(request));
        return responses.toResponse(result, user -> ResponseEntity.ok(UserAdminView.from(user)), request);
    }

    @DeleteMapping("/{userId}/roles/{role}")
    public ResponseEntity<Object> revoke(@CurrentUser AuthenticatedUser actor, @PathVariable UUID userId,
                                         @PathVariable String role, HttpServletRequest request) {
        Result<UserSummary> result = revokeRole.handle(actor, userId, role, CorrelationIdFilter.of(request));
        return responses.toResponse(result, user -> ResponseEntity.ok(UserAdminView.from(user)), request);
    }
}
