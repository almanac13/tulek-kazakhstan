package kz.mezun.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import kz.mezun.common.ApiException;
import kz.mezun.common.ClientAddress;
import kz.mezun.common.MezunProperties;
import kz.mezun.common.RateLimiter;
import kz.mezun.organization.AccessCodes;
import kz.mezun.organization.SchoolDirectory;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

  private static final Duration HOUR = Duration.ofHours(1);
  private static final int MAILS_PER_EMAIL = 5;
  private static final int MAILS_PER_ADDRESS = 60;

  record RegisterRequest(
      @NotBlank @Size(max = 40) String code,
      @NotBlank @Email @Size(max = 254) String email,
      @NotNull @Size(min = 10, max = 128) String password,
      @NotBlank @Size(max = 120) String fullName,
      @NotNull Integer graduationYear,
      @Schema(nullable = true) @Size(max = 20) String className,
      @NotNull @AssertTrue Boolean adult,
      @NotNull @AssertTrue Boolean consent,
      @NotBlank String consentVersion,
      @NotNull MailLocale locale) {

    @Override
    public String toString() {
      return "RegisterRequest";
    }
  }

  record AcceptInvitationRequest(
      @NotBlank @Size(max = 100) String token,
      @NotBlank @Size(max = 120) String fullName,
      @NotNull @Size(min = 10, max = 128) String password,
      @NotNull @AssertTrue Boolean adult,
      @NotNull @AssertTrue Boolean consent,
      @NotBlank String consentVersion) {

    @Override
    public String toString() {
      return "AcceptInvitationRequest";
    }
  }

  record TokenRequest(@NotBlank @Size(max = 100) String token) {

    @Override
    public String toString() {
      return "TokenRequest";
    }
  }

  record LoginRequest(
      @NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 128) String password) {

    @Override
    public String toString() {
      return "LoginRequest";
    }
  }

  record ForgotPasswordRequest(
      @NotBlank @Email @Size(max = 254) String email, @NotNull MailLocale locale) {

    @Override
    public String toString() {
      return "ForgotPasswordRequest";
    }
  }

  record ResetPasswordRequest(
      @NotBlank @Size(max = 100) String token,
      @NotNull @Size(min = 10, max = 128) String password) {

    @Override
    public String toString() {
      return "ResetPasswordRequest";
    }
  }

  private final AccessCodes codes;
  private final SchoolDirectory directory;
  private final Registrations registrations;
  private final Login login;
  private final PasswordResets resets;
  private final Invitations invitations;
  private final RateLimiter limiter;
  private final MezunProperties properties;

  AuthController(
      AccessCodes codes,
      SchoolDirectory directory,
      Registrations registrations,
      Login login,
      PasswordResets resets,
      Invitations invitations,
      RateLimiter limiter,
      MezunProperties properties) {
    this.codes = codes;
    this.directory = directory;
    this.registrations = registrations;
    this.login = login;
    this.resets = resets;
    this.invitations = invitations;
    this.limiter = limiter;
    this.properties = properties;
  }

  /** Ставит cookie XSRF-TOKEN, если её ещё нет. */
  @GetMapping("/csrf")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void csrf() {}

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.ACCEPTED)
  void register(@Valid @RequestBody RegisterRequest body, HttpServletRequest request) {
    var school = codes.verify(body.code(), ClientAddress.of(request));
    requireCurrentConsent(body.consentVersion());
    var generation =
        directory
            .generation(school.id(), body.graduationYear())
            .orElseThrow(() -> ApiException.badRequest("graduation_year_unknown"));
    limitMails(body.email(), request);
    registrations.register(
        new Registrations.NewRegistration(
            body.email().strip(),
            body.password(),
            body.fullName().strip(),
            generation.id(),
            body.className(),
            body.consentVersion(),
            body.locale()));
  }

  @PostMapping("/verify-email")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void verifyEmail(@Valid @RequestBody TokenRequest body) {
    registrations.confirm(body.token());
  }

  /** Аккаунт по приглашению на роль. Код лицея не нужен, заявка не создаётся. */
  @PostMapping("/accept-invitation")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void acceptInvitation(@Valid @RequestBody AcceptInvitationRequest body) {
    requireCurrentConsent(body.consentVersion());
    invitations.accept(
        body.token(), body.fullName().strip(), body.password(), body.consentVersion());
  }

  @PostMapping("/login")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void login(
      @Valid @RequestBody LoginRequest body,
      HttpServletRequest request,
      HttpServletResponse response) {
    UUID userId =
        login.authenticate(body.email().strip(), body.password(), ClientAddress.of(request));
    // Новая сессия при каждом входе: чужой заранее известный id не подойдёт.
    HttpSession previous = request.getSession(false);
    if (previous != null) {
      previous.invalidate();
    }
    var context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(
        UsernamePasswordAuthenticationToken.authenticated(userId.toString(), null, List.of()));
    SecurityContextHolder.setContext(context);
    new HttpSessionSecurityContextRepository().saveContext(context, request, response);
  }

  @PostMapping("/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void logout(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    if (session != null) {
      session.invalidate();
    }
    SecurityContextHolder.clearContext();
  }

  @PostMapping("/password/forgot")
  @ResponseStatus(HttpStatus.ACCEPTED)
  void forgotPassword(@Valid @RequestBody ForgotPasswordRequest body, HttpServletRequest request) {
    limitMails(body.email(), request);
    resets.request(body.email().strip(), body.locale());
  }

  @PostMapping("/password/reset")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void resetPassword(@Valid @RequestBody ResetPasswordRequest body) {
    resets.reset(body.token(), body.password());
  }

  private void requireCurrentConsent(String version) {
    if (!properties.consentVersion().equals(version)) {
      throw ApiException.conflict("consent_outdated");
    }
  }

  /** Не зависит от того, есть ли такой email, поэтому и 429 ничего не раскрывает. */
  private void limitMails(String email, HttpServletRequest request) {
    limiter.acquire("mail-address", ClientAddress.of(request), MAILS_PER_ADDRESS, HOUR);
    limiter.acquire("mail-email", email.strip().toLowerCase(Locale.ROOT), MAILS_PER_EMAIL, HOUR);
  }
}
