package com.marketplace.identity.api;

import com.marketplace.identity.application.ChangePassword;
import com.marketplace.identity.application.GetProfile;
import com.marketplace.identity.application.Profile;
import com.marketplace.identity.application.ProfileUpdate;
import com.marketplace.identity.application.UpdateProfile;
import com.marketplace.identity.domain.AuthenticatedUser;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ProblemDetailsFactory;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import com.marketplace.platform.web.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ProfileController {

    private final GetProfile getProfile;
    private final UpdateProfile updateProfile;
    private final ChangePassword changePassword;
    private final ResultResponses responses;
    private final ProblemDetailsFactory problemDetails;

    public ProfileController(GetProfile getProfile, UpdateProfile updateProfile, ChangePassword changePassword,
                             ResultResponses responses, ProblemDetailsFactory problemDetails) {
        this.getProfile = getProfile;
        this.updateProfile = updateProfile;
        this.changePassword = changePassword;
        this.responses = responses;
        this.problemDetails = problemDetails;
    }

    @GetMapping("/api/v1/me")
    public ResponseEntity<Object> me(@CurrentUser AuthenticatedUser principal, HttpServletRequest request) {
        return responses.toResponse(getProfile.handle(principal.id()),
                profile -> ResponseEntity.ok(ProfileView.from(profile)), request);
    }

    @PatchMapping("/api/v1/me")
    public ResponseEntity<Object> update(@CurrentUser AuthenticatedUser principal,
                                         @RequestBody UpdateProfileRequest body, HttpServletRequest request) {
        Result<Profile> result = updateProfile.handle(principal.id(),
                new ProfileUpdate(body.displayName(), body.phone(), body.city(), body.contactSharingEnabled()),
                CorrelationIdFilter.of(request));
        return responses.toResponse(result, profile -> ResponseEntity.ok(ProfileView.from(profile)), request);
    }

    @PutMapping("/api/v1/me/password")
    public ResponseEntity<Object> changePassword(@CurrentUser AuthenticatedUser principal,
                                                 @RequestBody ChangePasswordRequest body,
                                                 HttpServletRequest request) {
        Optional<DomainError> error = changePassword.handle(principal.id(), body.currentPassword(),
                body.newPassword());
        if (error.isPresent()) {
            DomainError problem = error.get();
            return ResponseEntity.status(problem.status())
                    .body(problemDetails.from(problem, CorrelationIdFilter.of(request)));
        }
        return ResponseEntity.noContent().build();
    }
}
