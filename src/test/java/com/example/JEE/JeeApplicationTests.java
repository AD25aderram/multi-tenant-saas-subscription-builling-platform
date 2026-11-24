package com.example.JEE;

import com.example.JEE.entity.Tenant;
import com.example.JEE.entity.AppUser;
import com.example.JEE.entity.Role;
import com.example.JEE.entity.UserRole;
import com.example.JEE.dto.TenantSignUpRequest;
import com.example.JEE.dto.TenantSignUpResult;
import com.example.JEE.dto.UserSignInRequest;
import com.example.JEE.dto.UserSignInResponse;
import com.example.JEE.services.UserSingInService;
import com.example.JEE.services.TenantSignUpService;
import com.example.JEE.services.exception.InvalidCredentialsException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class JeeApplicationTests {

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
		assertEquals(1, savedRole.getUsers().size());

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
		UserSignInResponse signInResponse = userSingInService.signIn(
				new UserSignInRequest("signup-" + suffix, adminEmail, password));
		assertEquals(result.adminUserId(), signInResponse.user_id());
		assertEquals("TENANT_ADMIN", signInResponse.user_role());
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

}
