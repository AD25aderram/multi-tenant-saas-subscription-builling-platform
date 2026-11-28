package com.example.JEE.services;

import com.example.JEE.dao.CustomerDao;
import com.example.JEE.dao.TenantDao;
import com.example.JEE.dto.CustomerRequest;
import com.example.JEE.dto.CustomerResponse;
import com.example.JEE.entity.Customer;
import com.example.JEE.entity.Tenant;
import com.example.JEE.services.exception.BusinessConflictException;
import com.example.JEE.services.exception.BusinessResourceNotFoundException;
import com.example.JEE.services.exception.BusinessRuleViolationException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

    private final CustomerDao customerDao;
    private final TenantDao tenantDao;
    private final CurrentTenantProvider currentTenantProvider;
    private final AuditService auditService;

    public CustomerService(
            CustomerDao customerDao,
            TenantDao tenantDao,
            CurrentTenantProvider currentTenantProvider,
            AuditService auditService) {
        this.customerDao = customerDao;
        this.tenantDao = tenantDao;
        this.currentTenantProvider = currentTenantProvider;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<CustomerResponse> listCustomers() {
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        return customerDao.findAllByTenant_IdOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomer(UUID customerId) {
        return toResponse(findCustomer(
                currentTenantProvider.requireCurrentTenantId(), customerId));
    }

    @Transactional
    public CustomerResponse createCustomer(CustomerRequest request) {
        validate(request);
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        String email = normalizeEmail(request.email());
        if (customerDao.existsByTenant_IdAndEmailIgnoreCase(tenantId, email)) {
            throw new BusinessConflictException("A customer with this email already exists");
        }

        Tenant tenant = tenantDao.findById(tenantId)
                .orElseThrow(() -> new BusinessResourceNotFoundException("Tenant was not found"));
        Customer customer = new Customer();
        customer.setTenant(tenant);
        applyRequest(customer, request, email);
        Customer savedCustomer = customerDao.save(customer);
        auditService.recordUserAction("CUSTOMER_CREATED", "Customer", savedCustomer.getId());
        return toResponse(savedCustomer);
    }

    @Transactional
    public CustomerResponse updateCustomer(UUID customerId, CustomerRequest request) {
        validate(request);
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        Customer customer = findCustomerForUpdate(tenantId, customerId);
        String email = normalizeEmail(request.email());
        if (customerDao.existsByTenant_IdAndEmailIgnoreCaseAndIdNot(
                tenantId, email, customerId)) {
            throw new BusinessConflictException("A customer with this email already exists");
        }

        applyRequest(customer, request, email);
        Customer savedCustomer = customerDao.save(customer);
        auditService.recordUserAction("CUSTOMER_UPDATED", "Customer", savedCustomer.getId());
        return toResponse(savedCustomer);
    }

    @Transactional
    public CustomerResponse archiveCustomer(UUID customerId) {
        UUID tenantId = currentTenantProvider.requireCurrentTenantId();
        Customer customer = findCustomerForUpdate(tenantId, customerId);
        customer.setStatus("ARCHIVED");
        Customer savedCustomer = customerDao.save(customer);
        auditService.recordUserAction("CUSTOMER_ARCHIVED", "Customer", savedCustomer.getId());
        return toResponse(savedCustomer);
    }

    private Customer findCustomer(UUID tenantId, UUID customerId) {
        return customerDao.findByTenant_IdAndId(tenantId, customerId)
                .orElseThrow(() -> new BusinessResourceNotFoundException("Customer was not found"));
    }

    private Customer findCustomerForUpdate(UUID tenantId, UUID customerId) {
        return customerDao.findByTenantIdAndCustomerIdForUpdate(tenantId, customerId)
                .orElseThrow(() -> new BusinessResourceNotFoundException("Customer was not found"));
    }

    private CustomerResponse toResponse(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getFirstName(),
                customer.getLastName(),
                customer.getEmail(),
                customer.getPhone(),
                customer.getCompanyName(),
                customer.getStatus());
    }

    private void applyRequest(Customer customer, CustomerRequest request, String email) {
        customer.setFirstName(request.firstName().trim());
        customer.setLastName(request.lastName().trim());
        customer.setEmail(email);
        customer.setPhone(normalizeOptional(request.phone()));
        customer.setCompanyName(normalizeOptional(request.companyName()));
    }

    private void validate(CustomerRequest request) {
        if (request == null || isBlank(request.firstName()) || isBlank(request.lastName())
                || isBlank(request.email())) {
            throw new BusinessRuleViolationException(
                    "First name, last name, and email are required");
        }
        requireMaxLength(request.firstName().trim(), 100, "First name");
        requireMaxLength(request.lastName().trim(), 100, "Last name");
        String email = request.email().trim();
        if (email.length() > 254 || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new BusinessRuleViolationException("A valid email address is required");
        }
        if (request.phone() != null) {
            requireMaxLength(request.phone().trim(), 30, "Phone");
        }
        if (request.companyName() != null) {
            requireMaxLength(request.companyName().trim(), 150, "Company name");
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeOptional(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private void requireMaxLength(String value, int maxLength, String fieldName) {
        if (value.length() > maxLength) {
            throw new BusinessRuleViolationException(
                    fieldName + " must be no longer than " + maxLength + " characters");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
