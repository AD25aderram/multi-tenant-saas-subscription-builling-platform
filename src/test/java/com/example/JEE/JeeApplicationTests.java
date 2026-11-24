package com.example.JEE;

import com.example.JEE.entity.Tenant;
import com.example.JEE.entity.AppUser;
import com.example.JEE.entity.Role;
import com.example.JEE.entity.UserRole;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class JeeApplicationTests {

	@Autowired
	private EntityManager entityManager;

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

		Role role = new Role();
		role.setName("TENANT_ADMIN");
		entityManager.persist(role);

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

}
