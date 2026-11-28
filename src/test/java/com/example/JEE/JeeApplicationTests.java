package com.example.JEE;

import com.example.JEE.entity.Tenant;
import com.example.JEE.entity.AppUser;
import com.example.JEE.entity.Role;
import com.example.JEE.entity.Plan;
import com.example.JEE.entity.PlanPrice;
import com.example.JEE.entity.Customer;
import com.example.JEE.entity.CustomerSubscription;
import com.example.JEE.entity.Invoice;
import com.example.JEE.entity.Payment;
import com.example.JEE.entity.TenantPaymentAccount;
import com.example.JEE.entity.AuditLog;
import com.example.JEE.entity.UserRole;
import com.example.JEE.entity.UserRoleId;
import com.example.JEE.dao.AuditLogDao;
import com.example.JEE.dao.InvoiceDao;
import com.example.JEE.dao.PaymentDao;
import com.example.JEE.dto.TenantSignUpRequest;
import com.example.JEE.dto.TenantSignUpResult;
import com.example.JEE.dto.UserSignInRequest;
import com.example.JEE.dto.CreateSubscriptionRequest;
import com.example.JEE.dto.PlanRequest;
import com.example.JEE.dto.SubscriptionResponse;
import com.example.JEE.dao.RefreshTokenDao;
import com.example.JEE.entity.RefreshToken;
import com.example.JEE.services.UserSingInService;
import com.example.JEE.services.TenantSignUpService;
import com.example.JEE.services.AuthenticatedSession;
import com.example.JEE.services.JwtTokenService;
import com.example.JEE.services.SubscriptionService;
import com.example.JEE.services.BillingService;
import com.example.JEE.services.PlanService;
import com.example.JEE.services.PaymentAttemptStore;
import com.example.JEE.services.EmailSender;
import com.example.JEE.services.exception.InvalidCredentialsException;
import com.example.JEE.services.exception.BusinessResourceNotFoundException;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import jakarta.persistence.EntityManager;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import com.example.JEE.integration.stripe.StripeGateway.CheckoutSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import org.mockito.ArgumentCaptor;

@SpringBootTest
@AutoConfigureMockMvc
class JeeApplicationTests {
	private static final String TEST_JWT_SECRET = generateJwtSecret();
	private static final String TEST_STRIPE_WEBHOOK_SECRET = "whsec_test_only";

	@DynamicPropertySource
	static void configureAuthenticationProperties(DynamicPropertyRegistry registry) {
		registry.add("app.auth.jwt.secret", () -> TEST_JWT_SECRET);
		registry.add("app.auth.cookies.secure", () -> false);
		registry.add("app.stripe.webhook-secret", () -> TEST_STRIPE_WEBHOOK_SECRET);
	}

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private TenantSignUpService tenantSignUpService;

	@Autowired
	private UserSingInService userSingInService;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtDecoder jwtDecoder;

	@Autowired
	private RefreshTokenDao refreshTokenDao;

	@Autowired
	private AuditLogDao auditLogDao;

	@Autowired
	private JwtTokenService jwtTokenService;

	@Autowired
	private SubscriptionService subscriptionService;

	@Autowired
	private PlanService planService;

	@Autowired
	private BillingService billingService;

	@Autowired
	private InvoiceDao invoiceDao;

	@Autowired
	private PaymentDao paymentDao;

	@Autowired
	private PaymentAttemptStore paymentAttemptStore;

	@MockitoBean
	private EmailSender emailSender;

	private static String generateJwtSecret() {
		byte[] secret = new byte[32];
		new SecureRandom().nextBytes(secret);
		return Base64.getEncoder().encodeToString(secret);
	}

	private void authenticateTenant(UUID tenantId, UUID userId) {
		Jwt jwt = Jwt.withTokenValue("test-token")
				.header("alg", "none")
				.claim("tenant_id", tenantId.toString())
				.claim("user_id", userId.toString())
				.build();
		JwtAuthenticationToken authentication = new JwtAuthenticationToken(
				jwt, List.of(new SimpleGrantedAuthority("ROLE_TENANT_MANAGER")));
		SecurityContextHolder.getContext().setAuthentication(authentication);
	}

	private AuthenticatedSession createTenantManagerSession(
			UUID tenantId, String tenantSlug, String managerEmail) {
		Tenant tenant = entityManager.find(Tenant.class, tenantId);
		Role managerRole = entityManager.createQuery(
						"select role from Role role where role.name = :name",
						Role.class)
				.setParameter("name", "TENANT_MANAGER")
				.getSingleResult();
		AppUser manager = new AppUser();
		manager.setTenant(tenant);
		manager.setEmail(managerEmail);
		manager.setPasswordHash(passwordEncoder.encode("secure-manager-password"));
		entityManager.persist(manager);
		entityManager.flush();

		UserRole assignment = new UserRole();
		assignment.setId(new UserRoleId());
		assignment.getId().setUserId(manager.getId());
		assignment.getId().setRoleId(managerRole.getId());
		assignment.setUser(manager);
		assignment.setRole(managerRole);
		entityManager.persist(assignment);
		entityManager.flush();

		return userSingInService.signIn(
				new UserSignInRequest(tenantSlug, managerEmail, "secure-manager-password"));
	}

	@Test
	void contextLoads() {
	}

	@Test
	void stripeCheckoutReturnRoutesArePublic() throws Exception {
		mockMvc.perform(get("/payment/success").param("session_id", "cs_test_example"))
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", "/payment-success.html"));

		mockMvc.perform(get("/payment/cancelled"))
				.andExpect(status().is3xxRedirection())
				.andExpect(header().string("Location", "/payment-cancelled.html"));

		mockMvc.perform(get("/payment-success.html"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Payment submitted")));
		mockMvc.perform(get("/payment-cancelled.html"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Checkout was cancelled")));
	}

	@Test
	void stripeWebhookRejectsInvalidSignatures() throws Exception {
		mockMvc.perform(post("/api/stripe/webhook")
						.header("Stripe-Signature", "t=1,v1=invalid")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	@Transactional
	void persistsTenantUsingFlywaySchema() {
		Tenant tenant = new Tenant();
		tenant.setName("Test Tenant");
		tenant.setSlug("test-" + UUID.randomUUID());
		tenant.setEmail("tenant@example.com");
		tenant.setCountry("US");
		tenant.setCurrency("USD");
		tenant.setTimezone("UTC");

		entityManager.persist(tenant);
		entityManager.flush();
		UUID tenantId = tenant.getId();
		entityManager.clear();

		Tenant savedTenant = entityManager.find(Tenant.class, tenantId);
		assertNotNull(savedTenant);
		assertEquals("Test Tenant", savedTenant.getName());
		assertEquals("US", savedTenant.getCountry());
		assertEquals("USD", savedTenant.getCurrency());
	}

	@Test
	@Transactional
	void navigatesFromUserToRolesAndTenant() {
		Tenant tenant = new Tenant();
		tenant.setName("Role Test Tenant");
		tenant.setSlug("role-test-" + UUID.randomUUID());
		tenant.setEmail("role-tenant@example.com");
		tenant.setCountry("US");
		tenant.setCurrency("USD");
		tenant.setTimezone("UTC");
		entityManager.persist(tenant);

		Role role = entityManager.createQuery(
						"select role from Role role where role.name = :name",
						Role.class)
				.setParameter("name", "TENANT_ADMIN")
				.getSingleResult();

		AppUser user = new AppUser();
		user.setTenant(tenant);
		user.setEmail("role-user-" + UUID.randomUUID() + "@example.com");
		user.setPasswordHash("test-hash");
		entityManager.persist(user);
		entityManager.flush();

		UserRole userRole = new UserRole();
		userRole.setUser(user);
		userRole.setRole(role);
		entityManager.persist(userRole);
		entityManager.flush();

		UUID userId = user.getId();
		UUID tenantId = tenant.getId();
		entityManager.clear();

		AppUser savedUser = entityManager.find(AppUser.class, userId);
		assertNotNull(savedUser);
		assertEquals("Role Test Tenant", savedUser.getTenant().getName());
		Role savedRole = savedUser.getRoles().iterator().next();
		assertEquals("TENANT_ADMIN", savedRole.getName());
		assertTrue(savedRole.getUsers().stream()
				.anyMatch(roleUser -> roleUser.getId().equals(savedUser.getId())));

		Tenant savedTenant = entityManager.find(Tenant.class, tenantId);
		assertEquals(1, savedTenant.getUsers().size());
	}

	@Test
	@Transactional
	void refreshesUpdatedAtWhenTenantChanges() throws InterruptedException {
		Tenant tenant = new Tenant();
		tenant.setName("Timestamp Test Tenant");
		tenant.setSlug("timestamp-test-" + UUID.randomUUID());
		tenant.setEmail("timestamp@example.com");
		tenant.setCountry("US");
		tenant.setCurrency("USD");
		tenant.setTimezone("UTC");
		entityManager.persist(tenant);
		entityManager.flush();
		entityManager.refresh(tenant);
		var previousUpdatedAt = tenant.getUpdatedAt();

		Thread.sleep(10);
		tenant.setName("Updated Timestamp Test Tenant");
		entityManager.flush();
		entityManager.refresh(tenant);

		assertTrue(tenant.getUpdatedAt().isAfter(previousUpdatedAt));
	}

	@Test
	@Transactional
	void signsUpTenantWithHashedAdminPasswordAndInitialPaymentAccount() {
		String suffix = UUID.randomUUID().toString();
		String password = "test-password";
		TenantSignUpResult result = tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Signup Tenant",
						"signup-" + suffix,
						"tenant-" + suffix + "@example.com",
						"US",
						"USD",
						"UTC",
						"admin-" + suffix + "@example.com",
						password));

		String adminEmail = "admin-" + suffix + "@example.com";
		AuthenticatedSession session = userSingInService.signIn(
				new UserSignInRequest("signup-" + suffix, adminEmail, password));
		assertEquals(result.adminUserId(), session.user().user_id());
		assertEquals("TENANT_ADMIN", session.user().user_role());
		Jwt accessToken = jwtDecoder.decode(session.accessToken());
		assertEquals(result.adminUserId().toString(), accessToken.getSubject());
		assertEquals(result.tenantId().toString(), accessToken.getClaimAsString("tenant_id"));
		assertEquals("access", accessToken.getClaimAsString("token_use"));
		assertEquals("TENANT_ADMIN", accessToken.getClaimAsStringList("roles").get(0));
		assertEquals("refresh", jwtDecoder.decode(session.refreshToken()).getClaimAsString("token_use"));
		AppUser admin = entityManager.find(AppUser.class, result.adminUserId());
		assertNotNull(admin);
		assertNotEquals(password, admin.getPasswordHash());
		assertTrue(passwordEncoder.matches(password, admin.getPasswordHash()));
		assertEquals(
				1L,
				entityManager.createQuery(
								"select count(link) from UserRole link "
										+ "where link.user.id = :userId and link.role.name = :roleName",
								Long.class)
						.setParameter("userId", admin.getId())
						.setParameter("roleName", "TENANT_ADMIN")
						.getSingleResult());
		assertEquals(
				"NOT_STARTED",
				entityManager.createQuery(
								"select account.onboardingStatus from TenantPaymentAccount account "
										+ "where account.tenant.id = :tenantId",
								String.class)
						.setParameter("tenantId", result.tenantId())
						.getSingleResult());
		assertEquals(
				1L,
				entityManager.createQuery(
								"select count(account) from TenantPaymentAccount account "
										+ "where account.tenant.id = :tenantId and account.stripeAccountId is null",
								Long.class)
						.setParameter("tenantId", result.tenantId())
						.getSingleResult());
		assertEquals(
				1L,
				entityManager.createQuery(
								"select count(audit) from AuditLog audit "
										+ "where audit.tenant.id = :tenantId and audit.action = :action",
								Long.class)
						.setParameter("tenantId", result.tenantId())
						.setParameter("action", "TENANT_REGISTERED")
						.getSingleResult());
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void rotatesRefreshTokenAndRejectsReuseAndLogout() {
		String suffix = UUID.randomUUID().toString();
		TenantSignUpResult registration = tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Refresh Tenant",
						"refresh-" + suffix,
						"tenant-" + suffix + "@example.com",
						"US",
						"USD",
						"UTC",
						"admin-" + suffix + "@example.com",
						"secure-test-password"));
		AuthenticatedSession initialSession = userSingInService.signIn(
				new UserSignInRequest(
						"refresh-" + suffix,
						"admin-" + suffix + "@example.com",
						"secure-test-password"));

		AuthenticatedSession rotatedSession =
				userSingInService.refresh(initialSession.refreshToken());
		assertEquals(registration.adminUserId(), rotatedSession.user().user_id());
		assertNotEquals(initialSession.refreshToken(), rotatedSession.refreshToken());
		assertThrows(
				InvalidCredentialsException.class,
				() -> userSingInService.refresh(initialSession.refreshToken()));

		userSingInService.logout(rotatedSession.refreshToken());
		assertThrows(
				InvalidCredentialsException.class,
				() -> userSingInService.refresh(rotatedSession.refreshToken()));

		List<String> actions = auditLogDao.findAllByTenant_IdOrderByCreatedAtDesc(
						registration.tenantId()).stream()
				.map(AuditLog::getAction)
				.toList();
		assertTrue(actions.contains("USER_SIGNED_IN"));
		assertFalse(actions.contains("REFRESH_TOKEN_ROTATED"));
		assertTrue(actions.contains("REFRESH_TOKEN_REJECTED"));
		assertTrue(actions.contains("USER_LOGGED_OUT"));
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void rejectsExpiredRefreshToken() {
		String suffix = UUID.randomUUID().toString();
		tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Expired Token Tenant",
						"expired-" + suffix,
						"tenant-" + suffix + "@example.com",
						"US",
						"USD",
						"UTC",
						"admin-" + suffix + "@example.com",
						"secure-test-password"));
		AuthenticatedSession session = userSingInService.signIn(
				new UserSignInRequest(
						"expired-" + suffix,
						"admin-" + suffix + "@example.com",
						"secure-test-password"));
		RefreshToken storedToken = refreshTokenDao.findByTokenHash(
						jwtTokenService.hashToken(session.refreshToken()))
				.orElseThrow();
		storedToken.setExpiresAt(java.time.Instant.now().minusSeconds(1));
		refreshTokenDao.saveAndFlush(storedToken);

		assertThrows(
				InvalidCredentialsException.class,
				() -> userSingInService.refresh(session.refreshToken()));
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void auditsFailedSignInWithoutRecordingCredentials() {
		String suffix = UUID.randomUUID().toString();
		TenantSignUpResult registration = tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Failed Sign-in Tenant",
						"failed-signin-" + suffix,
						"tenant-" + suffix + "@example.com",
						"US",
						"USD",
						"UTC",
						"admin-" + suffix + "@example.com",
						"secret-password"));

		assertThrows(
				InvalidCredentialsException.class,
				() -> userSingInService.signIn(
						new UserSignInRequest(
								"failed-signin-" + suffix,
								"admin-" + suffix + "@example.com",
								"wrong-password")));

		List<AuditLog> auditLogs = auditLogDao.findAllByTenant_IdOrderByCreatedAtDesc(
				registration.tenantId());
		AuditLog failedAttempt = auditLogs.stream()
				.filter(log -> "SIGN_IN_FAILED".equals(log.getAction()))
				.findFirst()
				.orElseThrow();
		assertNull(failedAttempt.getUser());
		assertEquals("AuthenticationAttempt", failedAttempt.getEntityType());
		assertFalse(failedAttempt.getAfterState().contains("wrong-password"));
		assertFalse(failedAttempt.getAfterState().contains("secret-password"));
	}

	@Test
	@Transactional
	void signInSetsHttpOnlyCookiesAndCookieAuthenticatesCurrentUser() throws Exception {
		String suffix = UUID.randomUUID().toString();
		TenantSignUpResult registration = tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Cookie Tenant",
						"cookie-" + suffix,
						"tenant-" + suffix + "@example.com",
						"US",
						"USD",
						"UTC",
						"admin-" + suffix + "@example.com",
						"secure-test-password"));
		String request = """
				{
				  "tenantSlug": "cookie-%s",
				  "email": "admin-%s@example.com",
				  "password": "secure-test-password"
				}
				""".formatted(suffix, suffix);

		var signInResult = mockMvc.perform(post("/api/auth/sign-in")
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.user_id").value(registration.adminUserId().toString()))
				.andExpect(jsonPath("$.user_role").value("TENANT_ADMIN"))
				.andReturn();
		Cookie accessCookie = signInResult.getResponse().getCookie("access_token");
		Cookie refreshCookie = signInResult.getResponse().getCookie("refresh_token");
		assertNotNull(accessCookie);
		assertNotNull(refreshCookie);
		assertTrue(accessCookie.isHttpOnly());
		assertTrue(refreshCookie.isHttpOnly());
		assertTrue(signInResult.getResponse().getHeader("Set-Cookie").contains("HttpOnly"));

		mockMvc.perform(get("/api/auth/me").cookie(accessCookie))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.user_id").value(registration.adminUserId().toString()))
				.andExpect(jsonPath("$.user_role").value("TENANT_ADMIN"));

		mockMvc.perform(post("/api/auth/logout").cookie(refreshCookie))
				.andExpect(status().isNoContent());
	}

	@Test
	@Transactional
	void registersTenantThroughControllerAndReturnsIds() throws Exception {
		String suffix = UUID.randomUUID().toString();
		String request = """
				{
				  "tenantName": "HTTP Signup Tenant",
				  "tenantSlug": "http-%s",
				  "tenantEmail": "tenant-%s@example.com",
				  "country": "US",
				  "currency": "USD",
				  "timezone": "UTC",
				  "adminEmail": "admin-%s@example.com",
				  "password": "secure-test-password"
				}
				""".formatted(suffix, suffix, suffix);

		mockMvc.perform(post("/api/tenants/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content(request))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.tenantId").isNotEmpty())
				.andExpect(jsonPath("$.adminUserId").isNotEmpty());
	}

	@Test
	@Transactional
	void onlyTenantAdminsCanCreateUsersInTheirTenant() throws Exception {
		String suffix = UUID.randomUUID().toString();
		String tenantSlug = "users-" + suffix;
		String adminEmail = "admin-" + suffix + "@example.com";
		tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"User Management Tenant",
						tenantSlug,
						"tenant-" + suffix + "@example.com",
						"US",
						"USD",
						"UTC",
						adminEmail,
						"secure-test-password"));

		Cookie csrfCookie = mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getCookie("XSRF-TOKEN");
		assertNotNull(csrfCookie);
		String csrfToken = csrfCookie.getValue();

		var adminLogin = mockMvc.perform(post("/api/auth/sign-in")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"tenantSlug":"%s","email":"%s","password":"secure-test-password"}
								""".formatted(tenantSlug, adminEmail)))
				.andExpect(status().isOk())
				.andReturn();
		Cookie adminAccessCookie = adminLogin.getResponse().getCookie("access_token");
		assertNotNull(adminAccessCookie);

		String memberEmail = "member-" + suffix + "@example.com";
		mockMvc.perform(post("/api/users")
						.cookie(adminAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"%s","password":"member-password","role":"TENANT_MANAGER"}
								""".formatted(memberEmail)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.userId").isNotEmpty())
				.andExpect(jsonPath("$.email").value(memberEmail))
				.andExpect(jsonPath("$.role").value("TENANT_MANAGER"));

		String accountantEmail = "accountant-" + suffix + "@example.com";
		mockMvc.perform(post("/api/users")
						.cookie(adminAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"%s","password":"accountant-password","role":"TENANT_ACCOUNTANT"}
								""".formatted(accountantEmail)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.role").value("TENANT_ACCOUNTANT"));

		mockMvc.perform(post("/api/users")
						.cookie(adminAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"admin-copy-%s@example.com","password":"member-password","role":"TENANT_ADMIN"}
								""".formatted(suffix)))
				.andExpect(status().isBadRequest());

		var memberLogin = mockMvc.perform(post("/api/auth/sign-in")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"tenantSlug":"%s","email":"%s","password":"member-password"}
								""".formatted(tenantSlug, memberEmail)))
				.andReturn();
		Cookie memberAccessCookie = memberLogin.getResponse().getCookie("access_token");
		assertNotNull(memberAccessCookie);

		var accountantLogin = mockMvc.perform(post("/api/auth/sign-in")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"tenantSlug":"%s","email":"%s","password":"accountant-password"}
								""".formatted(tenantSlug, accountantEmail)))
				.andExpect(status().isOk())
				.andReturn();
		Cookie accountantAccessCookie = accountantLogin.getResponse()
				.getCookie("access_token");
		assertNotNull(accountantAccessCookie);
		mockMvc.perform(get("/api/auth/me").cookie(accountantAccessCookie))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.user_role").value("TENANT_ACCOUNTANT"));
		mockMvc.perform(get("/api/invoices").cookie(accountantAccessCookie))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/customers").cookie(accountantAccessCookie))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/plans").cookie(accountantAccessCookie))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/subscriptions").cookie(accountantAccessCookie))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/audit-logs").cookie(accountantAccessCookie))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/users")
						.cookie(memberAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"second-%s@example.com","password":"member-password","role":"TENANT_ACCOUNTANT"}
								""".formatted(suffix)))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/users")
						.cookie(csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"email":"third-%s@example.com","password":"member-password","role":"TENANT_ACCOUNTANT"}
								""".formatted(suffix)))
				.andExpect(status().isForbidden());
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void passwordResetEmailsSingleUseTokenAndChangesPassword() throws Exception {
		String suffix = UUID.randomUUID().toString();
		String tenantSlug = "password-reset-" + suffix;
		String email = "reset-" + suffix + "@example.com";
		TenantSignUpResult registration = tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Password Reset Tenant",
						tenantSlug,
						"business-" + suffix + "@example.com",
						"US",
						"USD",
						"UTC",
						email,
						"old-secure-password"));
		userSingInService.signIn(
				new UserSignInRequest(tenantSlug, email, "old-secure-password"));
		assertEquals(1, refreshTokenDao.findAllByUser_IdAndRevokedAtIsNullAndExpiresAtAfter(
				registration.adminUserId(), Instant.now()).size());

		var csrfResponse = mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk())
				.andReturn();
		Cookie csrfCookie = csrfResponse.getResponse().getCookie("XSRF-TOKEN");
		assertNotNull(csrfCookie);
		String csrfToken = JsonPath.read(
				csrfResponse.getResponse().getContentAsString(), "$.token");

		mockMvc.perform(post("/api/auth/password-reset/request")
						.cookie(csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"tenantSlug":"unknown-%s","email":"unknown@example.com"}
								""".formatted(suffix)))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.message").value(
						"If the workspace and email match an account, reset instructions will be sent."));
		verifyNoInteractions(emailSender);

		mockMvc.perform(post("/api/auth/password-reset/request")
						.cookie(csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
						{"tenantSlug":"%s","email":"%s"}
						""".formatted(tenantSlug, email)))
				.andExpect(status().isAccepted());

		mockMvc.perform(post("/api/auth/password-reset/request")
								.cookie(csrfCookie)
								.header("X-XSRF-TOKEN", csrfToken)
								.contentType(MediaType.APPLICATION_JSON)
								.content("""
										{"tenantSlug":"%s","email":"%s"}
										""".formatted(tenantSlug, email)))
				.andExpect(status().isAccepted());

		ArgumentCaptor<String> resetUrlCaptor = ArgumentCaptor.forClass(String.class);
		verify(emailSender, times(1)).sendPasswordReset(
				eq(email), resetUrlCaptor.capture(), eq(Duration.ofMinutes(30)));
		String fragment = URI.create(resetUrlCaptor.getValue()).getRawFragment();
		assertNotNull(fragment);
		assertTrue(fragment.startsWith("password-reset?token="));
		String resetToken = fragment.substring("password-reset?token=".length());

		mockMvc.perform(post("/api/auth/password-reset/complete")
						.cookie(csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"token":"%s","newPassword":"new-secure-password"}
								""".formatted(resetToken)))
				.andExpect(status().isNoContent());
		assertTrue(refreshTokenDao.findAllByUser_IdAndRevokedAtIsNullAndExpiresAtAfter(
				registration.adminUserId(), Instant.now()).isEmpty());
		assertThrows(
				InvalidCredentialsException.class,
				() -> userSingInService.signIn(
						new UserSignInRequest(tenantSlug, email, "old-secure-password")));
		assertNotNull(userSingInService.signIn(
				new UserSignInRequest(tenantSlug, email, "new-secure-password")));

		mockMvc.perform(post("/api/auth/password-reset/complete")
						.cookie(csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"token":"%s","newPassword":"another-secure-password"}
								""".formatted(resetToken)))
				.andExpect(status().isUnauthorized());
	}

	@Test
	@Transactional
	void auditLogEndpointIsManagerOnlyAndTenantScoped() throws Exception {
		String firstSuffix = UUID.randomUUID().toString();
		String firstSlug = "audit-first-" + firstSuffix;
		String firstAdminEmail = "audit-admin-" + firstSuffix + "@example.com";
		TenantSignUpResult firstTenant = tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"First Audit Tenant",
						firstSlug,
						"first-audit-" + firstSuffix + "@example.com",
						"US",
						"USD",
						"UTC",
						firstAdminEmail,
						"secure-test-password"));
		AuthenticatedSession firstManager = createTenantManagerSession(
				firstTenant.tenantId(),
				firstSlug,
				"first-manager-" + firstSuffix + "@example.com");
		AuthenticatedSession firstAdmin = userSingInService.signIn(
				new UserSignInRequest(firstSlug, firstAdminEmail, "secure-test-password"));
		AuditLog historicalRefreshLog = new AuditLog();
		historicalRefreshLog.setTenant(entityManager.getReference(Tenant.class, firstTenant.tenantId()));
		historicalRefreshLog.setUser(entityManager.getReference(
				AppUser.class, firstManager.user().user_id()));
		historicalRefreshLog.setAction("REFRESH_TOKEN_ROTATED");
		historicalRefreshLog.setEntityType("AppUser");
		historicalRefreshLog.setEntityId(firstManager.user().user_id());
		auditLogDao.saveAndFlush(historicalRefreshLog);

		var firstPage = mockMvc.perform(get("/api/audit-logs")
						.param("page", "0")
						.param("size", "1")
						.cookie(new Cookie("access_token", firstManager.accessToken())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.size").value(1))
				.andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.totalPages").value(3))
				.andReturn();
		List<String> firstActions = JsonPath.read(
				firstPage.getResponse().getContentAsString(), "$.content[*].action");
		assertEquals(1, firstActions.size());

		mockMvc.perform(get("/api/audit-logs")
						.cookie(new Cookie("access_token", firstAdmin.accessToken())))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/audit-logs").param("size", "101")
						.cookie(new Cookie("access_token", firstManager.accessToken())))
				.andExpect(status().isBadRequest());

		String secondSuffix = UUID.randomUUID().toString();
		String secondSlug = "audit-second-" + secondSuffix;
		TenantSignUpResult secondTenant = tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Second Audit Tenant",
						secondSlug,
						"second-audit-" + secondSuffix + "@example.com",
						"US",
						"USD",
						"UTC",
						"second-admin-" + secondSuffix + "@example.com",
						"secure-test-password"));
		AuthenticatedSession secondManager = createTenantManagerSession(
				secondTenant.tenantId(),
				secondSlug,
				"second-manager-" + secondSuffix + "@example.com");

		var secondPage = mockMvc.perform(get("/api/audit-logs")
						.cookie(new Cookie("access_token", secondManager.accessToken())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2))
				.andReturn();
		List<String> secondEntityIds = JsonPath.read(
				secondPage.getResponse().getContentAsString(), "$.content[*].entityId");
		assertTrue(secondEntityIds.contains(secondTenant.tenantId().toString()));
		assertFalse(secondEntityIds.contains(firstTenant.tenantId().toString()));
	}

	@Test
	@Transactional
	void managesTenantPlansAndPreservesEffectivePriceHistory() throws Exception {
		String suffix = UUID.randomUUID().toString();
		String tenantSlug = "plans-" + suffix;
		String adminEmail = "admin-" + suffix + "@example.com";
		TenantSignUpResult registration = tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Plan Test Tenant",
						tenantSlug,
						"tenant-" + suffix + "@example.com",
						"US",
						"USD",
						"UTC",
						adminEmail,
						"secure-test-password"));

		Cookie csrfCookie = mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getCookie("XSRF-TOKEN");
		assertNotNull(csrfCookie);
		String csrfToken = csrfCookie.getValue();

		var login = mockMvc.perform(post("/api/auth/sign-in")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"tenantSlug":"%s","email":"%s","password":"secure-test-password"}
								""".formatted(tenantSlug, adminEmail)))
				.andExpect(status().isOk())
				.andReturn();
		Cookie accessCookie = login.getResponse().getCookie("access_token");
		assertNotNull(accessCookie);

		Tenant tenant = entityManager.find(Tenant.class, registration.tenantId());
		Role managerRole = entityManager.createQuery(
						"select role from Role role where role.name = :name",
						Role.class)
				.setParameter("name", "TENANT_MANAGER")
				.getSingleResult();
		String managerEmail = "manager-" + suffix + "@example.com";
		AppUser manager = new AppUser();
		manager.setTenant(tenant);
		manager.setEmail(managerEmail);
		manager.setPasswordHash(passwordEncoder.encode("secure-manager-password"));
		entityManager.persist(manager);
		entityManager.flush();

		UserRole managerAssignment = new UserRole();
		managerAssignment.setId(new UserRoleId());
		managerAssignment.getId().setUserId(manager.getId());
		managerAssignment.getId().setRoleId(managerRole.getId());
		managerAssignment.setUser(manager);
		managerAssignment.setRole(managerRole);
		entityManager.persist(managerAssignment);
		entityManager.flush();

		AuthenticatedSession managerSession = userSingInService.signIn(
				new UserSignInRequest(tenantSlug, managerEmail, "secure-manager-password"));
		assertEquals("TENANT_MANAGER", managerSession.user().user_role());
		Cookie managerAccessCookie = new Cookie("access_token", managerSession.accessToken());

		mockMvc.perform(post("/api/plans")
						.cookie(accessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Admin forbidden","description":"","billingInterval":"MONTHLY","intervalCount":1}
								"""))
				.andExpect(status().isForbidden());

		var createPlan = mockMvc.perform(post("/api/plans")
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Starter","description":"Entry plan","billingInterval":"MONTHLY","intervalCount":1}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.active").value(true))
				.andReturn();
		String planId = JsonPath.read(createPlan.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(post("/api/plans/{planId}/prices", planId)
						.cookie(accessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"amount":19.99,"currency":"USD","effectiveFrom":"2035-01-01T00:00:00Z"}
								"""))
				.andExpect(status().isForbidden());

		var firstPrice = mockMvc.perform(post("/api/plans/{planId}/prices", planId)
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"amount":19.99,"currency":"USD","effectiveFrom":"2035-01-01T00:00:00Z"}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.amountMinor").value(1999))
				.andReturn();
		String firstPriceId = JsonPath.read(firstPrice.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(get(
						"/api/plans/{planId}/prices/{priceId}/validate?at=2035-06-01T00:00:00Z",
						planId,
						firstPriceId)
						.cookie(accessCookie))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(firstPriceId));

		mockMvc.perform(get(
						"/api/plans/{planId}/prices/{priceId}/validate?at=2034-06-01T00:00:00Z",
						planId,
						firstPriceId)
						.cookie(accessCookie))
				.andExpect(status().isBadRequest());

		var secondPrice = mockMvc.perform(post("/api/plans/{planId}/prices", planId)
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"amount":29.99,"currency":"USD","effectiveFrom":"2036-01-01T00:00:00Z","effectiveUntil":"2036-06-01T00:00:00Z"}
								"""))
				.andExpect(status().isCreated())
				.andReturn();
		String secondPriceId = JsonPath.read(secondPrice.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(get("/api/plans").cookie(accessCookie))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].prices.length()").value(2))
				.andExpect(jsonPath("$[0].prices[0].amountMinor").value(2999));

		mockMvc.perform(get(
						"/api/plans/{planId}/prices/{priceId}/validate?at=2036-05-01T00:00:00Z",
						planId,
						secondPriceId)
						.cookie(accessCookie))
				.andExpect(status().isOk());

		mockMvc.perform(get(
						"/api/plans/{planId}/prices/{priceId}/validate?at=2036-06-01T00:00:00Z",
						planId,
						secondPriceId)
						.cookie(accessCookie))
				.andExpect(status().isBadRequest());

		PlanPrice savedHistoricalPrice = entityManager.find(
				PlanPrice.class, UUID.fromString(firstPriceId));
		assertNotNull(savedHistoricalPrice);
		assertNull(savedHistoricalPrice.getEffectiveUntil());

		mockMvc.perform(get(
						"/api/plans/{planId}/prices/{priceId}/validate?at=2036-01-01T00:00:00Z",
						planId,
						firstPriceId)
						.cookie(accessCookie))
				.andExpect(status().isBadRequest());

		mockMvc.perform(get(
						"/api/plans/{planId}/prices/{priceId}/validate?at=2037-01-01T00:00:00Z",
						planId,
						firstPriceId)
						.cookie(accessCookie))
				.andExpect(status().isBadRequest());

		mockMvc.perform(put("/api/plans/{planId}", planId)
						.cookie(accessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Admin forbidden","description":"","billingInterval":"MONTHLY","intervalCount":1}
								"""))
				.andExpect(status().isForbidden());

		mockMvc.perform(put("/api/plans/{planId}", planId)
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Starter Plus","description":"Updated plan","billingInterval":"YEARLY","intervalCount":2}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("Starter Plus"))
				.andExpect(jsonPath("$.billingInterval").value("YEARLY"));

		mockMvc.perform(patch("/api/plans/{planId}/deactivate", planId)
						.cookie(accessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken))
				.andExpect(status().isForbidden());

		mockMvc.perform(patch("/api/plans/{planId}/deactivate", planId)
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.active").value(false));

		mockMvc.perform(post("/api/plans/{planId}/prices", planId)
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"amount":39.99,"currency":"USD","effectiveFrom":"2037-01-01T00:00:00Z"}
								"""))
				.andExpect(status().isBadRequest());

		String otherSuffix = UUID.randomUUID().toString();
		TenantSignUpResult otherRegistration = tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Other Plan Tenant",
						"other-plans-" + otherSuffix,
						"other-tenant-" + otherSuffix + "@example.com",
						"US",
						"USD",
						"UTC",
						"other-admin-" + otherSuffix + "@example.com",
						"secure-test-password"));
		AuthenticatedSession otherSession = userSingInService.signIn(
				new UserSignInRequest(
						"other-plans-" + otherSuffix,
						"other-admin-" + otherSuffix + "@example.com",
						"secure-test-password"));
		mockMvc.perform(get("/api/plans")
						.cookie(new Cookie("access_token", otherSession.accessToken())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
		authenticateTenant(otherRegistration.tenantId(), UUID.randomUUID());
		try {
			UUID foreignPlanId = UUID.fromString(planId);
			UUID foreignPriceId = UUID.fromString(firstPriceId);
			assertThrows(BusinessResourceNotFoundException.class,
					() -> planService.updatePlan(
							foreignPlanId,
							new PlanRequest("Changed by another tenant", "", "MONTHLY", 1)));
			assertThrows(BusinessResourceNotFoundException.class,
					() -> planService.deactivatePlan(foreignPlanId));
			assertThrows(BusinessResourceNotFoundException.class,
					() -> planService.validatePrice(
							foreignPlanId, foreignPriceId, Instant.parse("2035-06-01T00:00:00Z")));
		} finally {
			SecurityContextHolder.clearContext();
		}

		assertEquals(registration.tenantId(), entityManager.find(
				Plan.class, UUID.fromString(planId)).getTenant().getId());
		assertEquals("Starter Plus", entityManager.find(
				Plan.class, UUID.fromString(planId)).getName());
		List<AuditLog> planAuditLogs = auditLogDao
				.findAllByTenant_IdOrderByCreatedAtDesc(registration.tenantId());
		assertTrue(planAuditLogs.stream().anyMatch(log -> "PLAN_CREATED".equals(log.getAction())));
		assertTrue(planAuditLogs.stream().anyMatch(log -> "PLAN_PRICE_ADDED".equals(log.getAction())));
		assertTrue(planAuditLogs.stream().anyMatch(log -> "PLAN_UPDATED".equals(log.getAction())));
		assertTrue(planAuditLogs.stream().anyMatch(log -> "PLAN_DEACTIVATED".equals(log.getAction())));
	}

	@Test
	@Transactional
	void managesCustomersForCurrentTenantAndRestrictsChangesToManagers() throws Exception {
		String suffix = UUID.randomUUID().toString();
		String tenantSlug = "customers-" + suffix;
		String adminEmail = "admin-" + suffix + "@example.com";
		TenantSignUpResult registration = tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Customer Test Tenant",
						tenantSlug,
						"tenant-" + suffix + "@example.com",
						"US",
						"USD",
						"UTC",
						adminEmail,
						"secure-test-password"));

		Cookie csrfCookie = mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getCookie("XSRF-TOKEN");
		assertNotNull(csrfCookie);
		String csrfToken = csrfCookie.getValue();
		var adminLogin = mockMvc.perform(post("/api/auth/sign-in")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"tenantSlug":"%s","email":"%s","password":"secure-test-password"}
								""".formatted(tenantSlug, adminEmail)))
				.andExpect(status().isOk())
				.andReturn();
		Cookie adminAccessCookie = adminLogin.getResponse().getCookie("access_token");
		assertNotNull(adminAccessCookie);

		Tenant tenant = entityManager.find(Tenant.class, registration.tenantId());
		Role managerRole = entityManager.createQuery(
						"select role from Role role where role.name = :name",
						Role.class)
				.setParameter("name", "TENANT_MANAGER")
				.getSingleResult();
		String managerEmail = "manager-" + suffix + "@example.com";
		AppUser manager = new AppUser();
		manager.setTenant(tenant);
		manager.setEmail(managerEmail);
		manager.setPasswordHash(passwordEncoder.encode("secure-manager-password"));
		entityManager.persist(manager);
		entityManager.flush();

		UserRole managerAssignment = new UserRole();
		managerAssignment.setId(new UserRoleId());
		managerAssignment.getId().setUserId(manager.getId());
		managerAssignment.getId().setRoleId(managerRole.getId());
		managerAssignment.setUser(manager);
		managerAssignment.setRole(managerRole);
		entityManager.persist(managerAssignment);
		entityManager.flush();
		AuthenticatedSession managerSession = userSingInService.signIn(
				new UserSignInRequest(tenantSlug, managerEmail, "secure-manager-password"));
		Cookie managerAccessCookie = new Cookie("access_token", managerSession.accessToken());

		mockMvc.perform(post("/api/customers")
						.cookie(adminAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"firstName":"Blocked","lastName":"Admin","email":"blocked@example.com"}
								"""))
				.andExpect(status().isForbidden());

		var createCustomer = mockMvc.perform(post("/api/customers")
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"firstName":"  Ada ","lastName":" Lovelace ","email":"ADA@example.com","phone":"555-0100","companyName":"Analytical Engines"}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.firstName").value("Ada"))
				.andExpect(jsonPath("$.email").value("ada@example.com"))
				.andExpect(jsonPath("$.status").value("ACTIVE"))
				.andReturn();
		String customerId = JsonPath.read(createCustomer.getResponse().getContentAsString(), "$.id");

		mockMvc.perform(post("/api/customers")
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"firstName":"Duplicate","lastName":"Customer","email":"ada@example.com"}
								"""))
				.andExpect(status().isConflict());

		mockMvc.perform(put("/api/customers/{customerId}", customerId)
						.cookie(adminAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"firstName":"Blocked","lastName":"Admin","email":"blocked@example.com"}
								"""))
				.andExpect(status().isForbidden());
		mockMvc.perform(patch("/api/customers/{customerId}/archive", customerId)
						.cookie(adminAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken))
				.andExpect(status().isForbidden());

		mockMvc.perform(put("/api/customers/{customerId}", customerId)
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"firstName":"Ada","lastName":"Byron","email":"ada@example.com","companyName":"Updated Company"}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lastName").value("Byron"))
				.andExpect(jsonPath("$.companyName").value("Updated Company"));

		mockMvc.perform(get("/api/customers").cookie(adminAccessCookie))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));
		mockMvc.perform(get("/api/customers/{customerId}", customerId)
						.cookie(managerAccessCookie))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(customerId));

		mockMvc.perform(patch("/api/customers/{customerId}/archive", customerId)
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ARCHIVED"));
		mockMvc.perform(get("/api/customers").cookie(managerAccessCookie))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].status").value("ARCHIVED"));

		String otherSuffix = UUID.randomUUID().toString();
		String otherTenantSlug = "other-customers-" + otherSuffix;
		String otherAdminEmail = "other-admin-" + otherSuffix + "@example.com";
		tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Other Customer Tenant",
						otherTenantSlug,
						"other-tenant-" + otherSuffix + "@example.com",
						"US",
						"USD",
						"UTC",
						otherAdminEmail,
						"secure-test-password"));
		AuthenticatedSession otherSession = userSingInService.signIn(
				new UserSignInRequest(
						otherTenantSlug, otherAdminEmail, "secure-test-password"));
		Cookie otherAccessCookie = new Cookie("access_token", otherSession.accessToken());
		mockMvc.perform(get("/api/customers").cookie(otherAccessCookie))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
		mockMvc.perform(get("/api/customers/{customerId}", customerId)
						.cookie(otherAccessCookie))
				.andExpect(status().isNotFound());

		Tenant otherTenant = entityManager.createQuery(
						"select tenant from Tenant tenant where tenant.slug = :slug",
						Tenant.class)
				.setParameter("slug", otherTenantSlug)
				.getSingleResult();
		String otherManagerEmail = "other-manager-" + otherSuffix + "@example.com";
		AppUser otherManager = new AppUser();
		otherManager.setTenant(otherTenant);
		otherManager.setEmail(otherManagerEmail);
		otherManager.setPasswordHash(passwordEncoder.encode("secure-manager-password"));
		entityManager.persist(otherManager);
		entityManager.flush();
		UserRole otherManagerAssignment = new UserRole();
		otherManagerAssignment.setId(new UserRoleId());
		otherManagerAssignment.getId().setUserId(otherManager.getId());
		otherManagerAssignment.getId().setRoleId(managerRole.getId());
		otherManagerAssignment.setUser(otherManager);
		otherManagerAssignment.setRole(managerRole);
		entityManager.persist(otherManagerAssignment);
		entityManager.flush();
		AuthenticatedSession otherManagerSession = userSingInService.signIn(
				new UserSignInRequest(
						otherTenantSlug, otherManagerEmail, "secure-manager-password"));
		Cookie otherManagerAccessCookie =
				new Cookie("access_token", otherManagerSession.accessToken());
		mockMvc.perform(put("/api/customers/{customerId}", customerId)
						.cookie(otherManagerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"firstName":"Intruder","lastName":"Update","email":"intruder@example.com"}
								"""))
				.andExpect(status().isNotFound());

		List<AuditLog> customerAuditLogs = auditLogDao
				.findAllByTenant_IdOrderByCreatedAtDesc(registration.tenantId());
		assertTrue(customerAuditLogs.stream()
				.anyMatch(log -> "CUSTOMER_CREATED".equals(log.getAction())));
		assertTrue(customerAuditLogs.stream()
				.anyMatch(log -> "CUSTOMER_UPDATED".equals(log.getAction())));
		assertTrue(customerAuditLogs.stream()
				.anyMatch(log -> "CUSTOMER_ARCHIVED".equals(log.getAction())));
		assertEquals(registration.tenantId(), entityManager.find(
				Customer.class, UUID.fromString(customerId)).getTenant().getId());
	}

	@Test
	@Transactional
	void managesTenantSubscriptionsAndEnforcesLifecycleRules() throws Exception {
		String suffix = UUID.randomUUID().toString();
		String tenantSlug = "subscriptions-" + suffix;
		String adminEmail = "admin-" + suffix + "@example.com";
		TenantSignUpResult registration = tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Subscription Test Tenant",
						tenantSlug,
						"tenant-" + suffix + "@example.com",
						"US",
						"USD",
						"UTC",
						adminEmail,
						"secure-test-password"));

		Cookie csrfCookie = mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getCookie("XSRF-TOKEN");
		assertNotNull(csrfCookie);
		String csrfToken = csrfCookie.getValue();
		var adminLogin = mockMvc.perform(post("/api/auth/sign-in")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"tenantSlug":"%s","email":"%s","password":"secure-test-password"}
								""".formatted(tenantSlug, adminEmail)))
				.andExpect(status().isOk())
				.andReturn();
		Cookie adminAccessCookie = adminLogin.getResponse().getCookie("access_token");
		assertNotNull(adminAccessCookie);

		Tenant tenant = entityManager.find(Tenant.class, registration.tenantId());
		Role managerRole = entityManager.createQuery(
						"select role from Role role where role.name = :name",
						Role.class)
				.setParameter("name", "TENANT_MANAGER")
				.getSingleResult();
		String managerEmail = "manager-" + suffix + "@example.com";
		AppUser manager = new AppUser();
		manager.setTenant(tenant);
		manager.setEmail(managerEmail);
		manager.setPasswordHash(passwordEncoder.encode("secure-manager-password"));
		entityManager.persist(manager);
		entityManager.flush();
		UserRole managerAssignment = new UserRole();
		managerAssignment.setId(new UserRoleId());
		managerAssignment.getId().setUserId(manager.getId());
		managerAssignment.getId().setRoleId(managerRole.getId());
		managerAssignment.setUser(manager);
		managerAssignment.setRole(managerRole);
		entityManager.persist(managerAssignment);
		entityManager.flush();
		AuthenticatedSession managerSession = userSingInService.signIn(
				new UserSignInRequest(tenantSlug, managerEmail, "secure-manager-password"));
		Cookie managerAccessCookie = new Cookie("access_token", managerSession.accessToken());

		var createCustomer = mockMvc.perform(post("/api/customers")
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"firstName":"First","lastName":"Subscriber","email":"first-%s@example.com"}
								""".formatted(suffix)))
				.andExpect(status().isCreated())
				.andReturn();
		String customerId = JsonPath.read(createCustomer.getResponse().getContentAsString(), "$.id");
		var createSecondCustomer = mockMvc.perform(post("/api/customers")
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"firstName":"Second","lastName":"Subscriber","email":"second-%s@example.com"}
								""".formatted(suffix)))
				.andExpect(status().isCreated())
				.andReturn();
		String secondCustomerId =
				JsonPath.read(createSecondCustomer.getResponse().getContentAsString(), "$.id");

		var createPlan = mockMvc.perform(post("/api/plans")
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"name":"Monthly","description":"","billingInterval":"MONTHLY","intervalCount":1}
								"""))
				.andExpect(status().isCreated())
				.andReturn();
		String planId = JsonPath.read(createPlan.getResponse().getContentAsString(), "$.id");
		var createPrice = mockMvc.perform(post("/api/plans/{planId}/prices", planId)
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"amount":19.99,"currency":"USD","effectiveFrom":"2020-01-01T00:00:00Z"}
								"""))
				.andExpect(status().isCreated())
				.andReturn();
		String currentPriceId = JsonPath.read(createPrice.getResponse().getContentAsString(), "$.id");

		String createSubscriptionRequest = """
				{"customerId":"%s","planId":"%s","planPriceId":"%s"}
				""".formatted(customerId, planId, currentPriceId);
		mockMvc.perform(post("/api/subscriptions")
						.cookie(adminAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(createSubscriptionRequest))
				.andExpect(status().isForbidden());

		var createSubscription = mockMvc.perform(post("/api/subscriptions")
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content(createSubscriptionRequest))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("PENDING"))
				.andExpect(jsonPath("$.currentPrice.amountMinor").value(1999))
				.andExpect(jsonPath("$.billingInterval").value("MONTHLY"))
				.andReturn();
		String subscriptionId =
				JsonPath.read(createSubscription.getResponse().getContentAsString(), "$.id");
		assertEquals(1, invoiceDao.findAllBySubscription_IdOrderByPeriodStartAsc(
				UUID.fromString(subscriptionId)).size());
		String initialPeriodEnd =
				JsonPath.read(createSubscription.getResponse().getContentAsString(), "$.currentPeriodEnd");

		var createSecondSubscription = mockMvc.perform(post("/api/subscriptions")
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"customerId":"%s","planId":"%s","planPriceId":"%s"}
								""".formatted(secondCustomerId, planId, currentPriceId)))
				.andExpect(status().isCreated())
				.andReturn();
		String secondSubscriptionId =
				JsonPath.read(createSecondSubscription.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(get("/api/invoices").cookie(managerAccessCookie))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));
		mockMvc.perform(post("/api/subscriptions/{subscriptionId}/cancel", secondSubscriptionId)
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken))
				.andExpect(status().isBadRequest());

		authenticateTenant(registration.tenantId(), manager.getId());
		try {
			assertEquals("ACTIVE", subscriptionService.confirmPayment(
					UUID.fromString(subscriptionId)).status());
			assertEquals("PAST_DUE", subscriptionService.markInvoiceOverdue(
					UUID.fromString(subscriptionId)).status());
			assertEquals("ACTIVE", subscriptionService.confirmPayment(
					UUID.fromString(subscriptionId)).status());
			assertEquals("ACTIVE", subscriptionService.confirmPayment(
					UUID.fromString(secondSubscriptionId)).status());
		} finally {
			SecurityContextHolder.clearContext();
		}
		mockMvc.perform(post("/api/subscriptions/{subscriptionId}/cancel", secondSubscriptionId)
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELED"));

		var createNextPrice = mockMvc.perform(post("/api/plans/{planId}/prices", planId)
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"amount":29.99,"currency":"USD","effectiveFrom":"%s"}
								""".formatted(initialPeriodEnd)))
				.andExpect(status().isCreated())
				.andReturn();
		String nextPriceId = JsonPath.read(createNextPrice.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(patch("/api/subscriptions/{subscriptionId}/price", subscriptionId)
						.cookie(adminAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"planPriceId":"%s"}
								""".formatted(nextPriceId)))
				.andExpect(status().isForbidden());
		mockMvc.perform(patch("/api/subscriptions/{subscriptionId}/price", subscriptionId)
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"planPriceId":"%s"}
								""".formatted(nextPriceId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.currentPrice.id").value(currentPriceId))
				.andExpect(jsonPath("$.scheduledPrice.id").value(nextPriceId))
				.andExpect(jsonPath("$.scheduledPrice.amountMinor").value(2999));

		authenticateTenant(registration.tenantId(), manager.getId());
		try {
			SubscriptionResponse renewed = subscriptionService.advancePeriod(
					UUID.fromString(subscriptionId),
					java.time.Instant.parse(initialPeriodEnd).plusSeconds(1));
			assertEquals("ACTIVE", renewed.status());
			assertEquals(nextPriceId, renewed.currentPrice().id().toString());
			assertNull(renewed.scheduledPrice());
			assertEquals(initialPeriodEnd, renewed.currentPeriodStart().toString());
			assertTrue(renewed.currentPeriodEnd().isAfter(renewed.currentPeriodStart()));
		} finally {
			SecurityContextHolder.clearContext();
		}

		mockMvc.perform(patch(
						"/api/subscriptions/{subscriptionId}/cancel-at-period-end",
						subscriptionId)
						.cookie(managerAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"enabled":true}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ACTIVE"))
				.andExpect(jsonPath("$.cancelAtPeriodEnd").value(true));
		mockMvc.perform(patch(
						"/api/subscriptions/{subscriptionId}/cancel-at-period-end",
						subscriptionId)
						.cookie(adminAccessCookie, csrfCookie)
						.header("X-XSRF-TOKEN", csrfToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"enabled":false}
								"""))
				.andExpect(status().isForbidden());

		String renewedPeriodEnd;
		authenticateTenant(registration.tenantId(), manager.getId());
		try {
			renewedPeriodEnd = subscriptionService.getSubscription(
					UUID.fromString(subscriptionId)).currentPeriodEnd().toString();
			assertEquals("CANCELED", subscriptionService.advancePeriod(
					UUID.fromString(subscriptionId),
					java.time.Instant.parse(renewedPeriodEnd).plusSeconds(1)).status());
			assertThrows(BusinessRuleViolationException.class,
					() -> subscriptionService.confirmPayment(UUID.fromString(secondSubscriptionId)));
		} finally {
			SecurityContextHolder.clearContext();
		}
		mockMvc.perform(get("/api/subscriptions").cookie(managerAccessCookie))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));

		String otherSuffix = UUID.randomUUID().toString();
		TenantSignUpResult otherRegistration = tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Other Subscription Tenant",
						"other-subscriptions-" + otherSuffix,
						"other-tenant-" + otherSuffix + "@example.com",
						"US",
						"USD",
						"UTC",
						"other-admin-" + otherSuffix + "@example.com",
						"secure-test-password"));
		authenticateTenant(otherRegistration.tenantId(), UUID.randomUUID());
		try {
			assertThrows(BusinessResourceNotFoundException.class,
					() -> subscriptionService.subscribe(new CreateSubscriptionRequest(
							UUID.fromString(customerId),
							UUID.fromString(planId),
							UUID.fromString(currentPriceId))));
			assertThrows(BusinessResourceNotFoundException.class,
					() -> subscriptionService.getSubscription(UUID.fromString(subscriptionId)));
		} finally {
			SecurityContextHolder.clearContext();
		}

		CustomerSubscription savedSubscription = entityManager.find(
				CustomerSubscription.class, UUID.fromString(subscriptionId));
		assertEquals(registration.tenantId(), savedSubscription.getTenant().getId());
		assertEquals("CANCELED", savedSubscription.getStatus());
		List<AuditLog> subscriptionAuditLogs = auditLogDao
				.findAllByTenant_IdOrderByCreatedAtDesc(registration.tenantId());
		assertTrue(subscriptionAuditLogs.stream()
				.anyMatch(log -> "SUBSCRIPTION_CREATED".equals(log.getAction())));
		assertTrue(subscriptionAuditLogs.stream()
				.anyMatch(log -> "SUBSCRIPTION_PRICE_CHANGE_SCHEDULED".equals(log.getAction())));
		assertTrue(subscriptionAuditLogs.stream()
				.anyMatch(log -> "SUBSCRIPTION_CANCELED".equals(log.getAction())));
	}

	@Test
	@Transactional
	void createsInitialAndRenewalInvoicesIdempotentlyAndMarksOverdue() throws Exception {
		Instant now = Instant.now();
		Instant periodStart = now.minus(45, ChronoUnit.DAYS);
		Instant periodEnd = now.minus(15, ChronoUnit.DAYS);

		Tenant tenant = new Tenant();
		tenant.setName("Billing Test Tenant");
		tenant.setSlug("billing-" + UUID.randomUUID());
		tenant.setEmail("billing-" + UUID.randomUUID() + "@example.com");
		tenant.setCountry("US");
		tenant.setCurrency("USD");
		tenant.setTimezone("UTC");
		entityManager.persist(tenant);
		entityManager.flush();

		Customer customer = new Customer();
		customer.setTenant(tenant);
		customer.setFirstName("Billing");
		customer.setLastName("Customer");
		customer.setEmail("customer-" + UUID.randomUUID() + "@example.com");
		entityManager.persist(customer);

		Plan plan = new Plan();
		plan.setTenant(tenant);
		plan.setName("Monthly plan");
		plan.setDescription("");
		plan.setBillingInterval("MONTHLY");
		plan.setIntervalCount(1);
		entityManager.persist(plan);
		entityManager.flush();

		PlanPrice price = new PlanPrice();
		price.setTenant(tenant);
		price.setPlan(plan);
		price.setAmountMinor(2500);
		price.setCurrency("USD");
		price.setEffectiveFrom(periodStart.minus(1, ChronoUnit.DAYS));
		entityManager.persist(price);
		entityManager.flush();

		CustomerSubscription subscription = new CustomerSubscription();
		subscription.setTenant(tenant);
		subscription.setCustomer(customer);
		subscription.setPlan(plan);
		subscription.setPlanPrice(price);
		subscription.setStatus("ACTIVE");
		subscription.setBillingInterval("MONTHLY");
		subscription.setIntervalCount(1);
		subscription.setBillingAnchorDay(periodStart.atZone(ZoneOffset.UTC).getDayOfMonth());
		subscription.setStartDate(periodStart);
		subscription.setCurrentPeriodStart(periodStart);
		subscription.setCurrentPeriodEnd(periodEnd);
		subscription.setNextBillingDate(periodEnd);
		entityManager.persist(subscription);
		entityManager.flush();

		Invoice initialInvoice = billingService.createInitialInvoice(subscription);
		assertEquals("OPEN", initialInvoice.getStatus());
		assertEquals(2500, initialInvoice.getTotalMinor());
		assertEquals(1, invoiceDao.findAllBySubscription_IdOrderByPeriodStartAsc(
				subscription.getId()).size());
		assertEquals(initialInvoice.getId(), billingService.createInitialInvoice(subscription).getId());
		var paymentAttempt =
				paymentAttemptStore.reserve(tenant.getId(), initialInvoice.getId());
		assertNotNull(paymentAttempt.paymentId());
		assertTrue(paymentDao.findByTenant_IdAndId(
				tenant.getId(), paymentAttempt.paymentId()).isPresent());

		billingService.processHourlyBilling(now);
		assertEquals(2, invoiceDao.findAllBySubscription_IdOrderByPeriodStartAsc(
				subscription.getId()).size());
		billingService.processHourlyBilling(now);
		assertEquals(2, invoiceDao.findAllBySubscription_IdOrderByPeriodStartAsc(
				subscription.getId()).size());

		AppUser billingActor = new AppUser();
		billingActor.setTenant(tenant);
		billingActor.setEmail("billing-actor-" + UUID.randomUUID() + "@example.com");
		billingActor.setPasswordHash(passwordEncoder.encode("secure-test-password"));
		entityManager.persist(billingActor);
		entityManager.flush();
		authenticateTenant(tenant.getId(), billingActor.getId());
		try {
			assertEquals("VOID", billingService.voidInvoice(initialInvoice.getId()).getStatus());
		} finally {
			SecurityContextHolder.clearContext();
		}

		Invoice renewalInvoice = invoiceDao.findAllBySubscription_IdOrderByPeriodStartAsc(
				subscription.getId()).get(1);
		renewalInvoice.setDueDate(now.minus(1, ChronoUnit.SECONDS));
		entityManager.flush();
		billingService.processHourlyBilling(now);
		assertEquals("OVERDUE", renewalInvoice.getStatus());
		assertEquals("PAST_DUE", subscription.getStatus());

		TenantPaymentAccount tenantPaymentAccount = new TenantPaymentAccount();
		tenantPaymentAccount.setTenant(tenant);
		tenantPaymentAccount.setStripeAccountId("acct_webhook_test");
		entityManager.persist(tenantPaymentAccount);
		entityManager.flush();

		var renewalPaymentAttempt =
				paymentAttemptStore.reserve(tenant.getId(), renewalInvoice.getId());
		String checkoutSessionId = "cs_test_" + UUID.randomUUID().toString().replace("-", "");
		paymentAttemptStore.attachCheckoutSession(
				tenant.getId(),
				renewalPaymentAttempt.paymentId(),
				new CheckoutSession(
						checkoutSessionId,
						"https://checkout.stripe.test/session",
						Instant.now().plus(1, ChronoUnit.HOURS)));

		String eventPayload = """
				{"id":"evt_%s","type":"checkout.session.completed","created":%d,
				 "account":"acct_webhook_test","data":{"object":{"id":"%s",
				 "payment_status":"paid","amount_total":2500,"currency":"usd",
				 "payment_intent":"pi_test_%s"}}}
				""".formatted(
				UUID.randomUUID().toString().replace("-", ""),
				Instant.now().getEpochSecond(),
				checkoutSessionId,
				UUID.randomUUID().toString().replace("-", ""));
		String signatureHeader = signedStripeWebhookHeader(eventPayload);

		mockMvc.perform(post("/api/stripe/webhook")
						.header("Stripe-Signature", signatureHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content(eventPayload))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/stripe/webhook")
						.header("Stripe-Signature", signatureHeader)
						.contentType(MediaType.APPLICATION_JSON)
						.content(eventPayload))
				.andExpect(status().isOk());

		Payment completedPayment = paymentDao.findByTenant_IdAndId(
				tenant.getId(), renewalPaymentAttempt.paymentId()).orElseThrow();
		assertEquals("SUCCEEDED", completedPayment.getStatus());
		assertEquals("PAID", renewalInvoice.getStatus());
		assertEquals("ACTIVE", subscription.getStatus());
		assertNotNull(renewalInvoice.getPaidAt());
		List<AuditLog> billingAuditLogs = auditLogDao
				.findAllByTenant_IdOrderByCreatedAtDesc(tenant.getId());
		assertTrue(billingAuditLogs.stream()
				.anyMatch(log -> "INVOICE_VOIDED".equals(log.getAction())));
		assertTrue(billingAuditLogs.stream()
				.anyMatch(log -> "PAYMENT_SUCCEEDED".equals(log.getAction())));
		assertTrue(billingAuditLogs.stream()
				.anyMatch(log -> "INVOICE_PAID".equals(log.getAction())));
		assertTrue(billingAuditLogs.stream()
				.anyMatch(log -> "SUBSCRIPTION_ACTIVATED".equals(log.getAction())));

		String otherSuffix = UUID.randomUUID().toString();
		TenantSignUpResult otherRegistration = tenantSignUpService.signUp(
				new TenantSignUpRequest(
						"Other Invoice Tenant",
						"other-invoices-" + otherSuffix,
						"other-invoice-tenant-" + otherSuffix + "@example.com",
						"US",
						"USD",
						"UTC",
						"other-invoice-admin-" + otherSuffix + "@example.com",
						"secure-test-password"));
		authenticateTenant(otherRegistration.tenantId(), UUID.randomUUID());
		try {
			assertThrows(
					BusinessResourceNotFoundException.class,
					() -> billingService.voidInvoice(initialInvoice.getId()));
		} finally {
			SecurityContextHolder.clearContext();
		}
		AuthenticatedSession otherSession = userSingInService.signIn(
				new UserSignInRequest(
						"other-invoices-" + otherSuffix,
						"other-invoice-admin-" + otherSuffix + "@example.com",
						"secure-test-password"));
		mockMvc.perform(get("/api/invoices")
						.cookie(new Cookie("access_token", otherSession.accessToken())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
	}

	private static String signedStripeWebhookHeader(String payload) throws Exception {
		long timestamp = Instant.now().getEpochSecond();
		Mac mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(
				TEST_STRIPE_WEBHOOK_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
		byte[] signature = mac.doFinal(
				(timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
		return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(signature);
	}

}
