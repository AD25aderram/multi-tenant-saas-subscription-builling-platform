package com.example.JEE;

import com.example.JEE.entity.Tenant;
import com.example.JEE.entity.AppUser;
import com.example.JEE.entity.Role;
import com.example.JEE.entity.UserRole;
import com.example.JEE.dto.TenantSignUpRequest;
import com.example.JEE.dto.TenantSignUpResult;
import com.example.JEE.dto.UserSignInRequest;
import com.example.JEE.dao.RefreshTokenDao;
import com.example.JEE.entity.RefreshToken;
import com.example.JEE.services.UserSingInService;
import com.example.JEE.services.TenantSignUpService;
import com.example.JEE.services.AuthenticatedSession;
import com.example.JEE.services.JwtTokenService;
import com.example.JEE.services.exception.InvalidCredentialsException;
import jakarta.servlet.http.Cookie;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class JeeApplicationTests {
	private static final String TEST_JWT_SECRET = generateJwtSecret();

	@DynamicPropertySource
	static void configureAuthenticationProperties(DynamicPropertyRegistry registry) {
		registry.add("app.auth.jwt.secret", () -> TEST_JWT_SECRET);
		registry.add("app.auth.cookies.secure", () -> false);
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
	private JwtTokenService jwtTokenService;

	private static String generateJwtSecret() {
		byte[] secret = new byte[32];
		new SecureRandom().nextBytes(secret);
		return Base64.getEncoder().encodeToString(secret);
	}

	@Test
	void contextLoads() {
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
		assertThrows(
				InvalidCredentialsException.class,
				() -> userSingInService.signIn(
						new UserSignInRequest("signup-" + suffix, adminEmail, "wrong-password")));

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
	@Transactional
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
	}

	@Test
	@Transactional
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
		entityManager.flush();

		assertThrows(
				InvalidCredentialsException.class,
				() -> userSingInService.refresh(session.refreshToken()));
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

}
