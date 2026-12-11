package com.marketplace.identity.api;

import com.marketplace.identity.application.AuthResult;
import com.marketplace.identity.application.ChangePassword;
import com.marketplace.identity.application.ConfirmPasswordReset;
import com.marketplace.identity.application.LoginUser;
import com.marketplace.identity.application.LogoutUser;
import com.marketplace.identity.application.RefreshSession;
import com.marketplace.identity.application.RegisterCommand;
import com.marketplace.identity.application.RegisterUser;
import com.marketplace.identity.application.RequestPasswordReset;
import com.marketplace.platform.error.DomainError;
import com.marketplace.platform.error.ProblemDetailsFactory;
import com.marketplace.platform.error.Result;
import com.marketplace.platform.error.ResultResponses;
import com.marketplace.platform.web.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final RegisterUser registerUser;
    private final LoginUser loginUser;
    private final RefreshSession refreshSession;
    private final LogoutUser logoutUser;
    private final RequestPasswordReset requestPasswordReset;
    private final ConfirmPasswordReset confirmPasswordReset;
    private final ChangePassword changePassword;
    private final RefreshCookie cookie;
    private final ResultResponses responses;
    private final ProblemDetailsFactory problemDetails;

    public AuthController(RegisterUser registerUser, LoginUser loginUser, RefreshSession refreshSession,
                          LogoutUser logoutUser, RequestPasswordReset requestPasswordReset,
                          ConfirmPasswordReset confirmPasswordReset, ChangePassword changePassword,
                          RefreshCookie cookie, ResultResponses responses, ProblemDetailsFactory problemDetails) {
        this.registerUser = registerUser;
        this.loginUser = loginUser;
        this.refreshSession = refreshSession;
        this.logoutUser = logoutUser;
        this.requestPasswordReset = requestPasswordReset;
        this.confirmPasswordReset = confirmPasswordReset;
        this.changePassword = changePassword;
        this.cookie = cookie;
        this.responses = responses;
        this.problemDetails = problemDetails;
    }

    @PostMapping("/register")
    public ResponseEntity<Object> register(@Valid @RequestBody RegisterRequest body, HttpServletRequest request,
                                           HttpServletResponse response) {
        RegisterCommand command = new RegisterCommand(body.email(), body.password(), body.displayName(),
                body.phone(), body.city(), body.acceptedTerms(), body.acceptedPrivacy(),
                Boolean.TRUE.equals(body.marketingOptIn()), body.termsVersion(), body.privacyVersion());
        Result<AuthResult> result = registerUser.handle(command, RequestContexts.of(request));
        return responses.toResponse(result, auth -> {
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.issue(auth.refreshToken()).toString());
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(new AuthResponse(UserView.from(auth.user()), auth.accessToken()));
        }, request);
    }

    @PostMapping("/login")
    public ResponseEntity<Object> login(@Valid @RequestBody LoginRequest body, HttpServletRequest request,
                                        HttpServletResponse response) {
        Result<AuthResult> result = loginUser.handle(body.email(), body.password(), RequestContexts.of(request));
        return responses.toResponse(result, auth -> {
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.issue(auth.refreshToken()).toString());
            return ResponseEntity.ok(new LoginResponse(UserView.from(auth.user()), auth.accessToken(),
                    auth.expiresInSeconds()));
        }, request);
    }

    @PostMapping("/refresh")
    public ResponseEntity<Object> refresh(HttpServletRequest request, HttpServletResponse response) {
        Result<AuthResult> result = refreshSession.handle(cookie.read(request), RequestContexts.of(request));
        return responses.toResponse(result, auth -> {
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.issue(auth.refreshToken()).toString());
            return ResponseEntity.ok(new TokenResponse(auth.accessToken(), auth.expiresInSeconds()));
        }, request);
    }

    @PostMapping("/logout")
    public ResponseEntity<Object> logout(HttpServletRequest request, HttpServletResponse response) {
        logoutUser.handle(cookie.read(request));
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.clear().toString());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password-reset/request")
    public ResponseEntity<Object> requestReset(@Valid @RequestBody PasswordResetRequest body) {
        requestPasswordReset.handle(body.email());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("status", "accepted"));
    }

    @PostMapping("/password-reset/confirm")
    public ResponseEntity<Object> confirmReset(@Valid @RequestBody PasswordResetConfirmRequest body,
                                               HttpServletRequest request) {
        Optional<DomainError> error = confirmPasswordReset.handle(body.token(), body.newPassword());
        if (error.isPresent()) {
            return problemResponse(error.get(), request);
        }
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<Object> problemResponse(DomainError error, HttpServletRequest request) {
        return ResponseEntity.status(error.status())
                .body(problemDetails.from(error, CorrelationIdFilter.of(request)));
    }
}
