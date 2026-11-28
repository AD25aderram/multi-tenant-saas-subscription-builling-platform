package com.example.JEE.integration.stripe;

import com.example.JEE.integration.stripe.StripeGateway.CheckoutRequest;
import com.example.JEE.integration.stripe.StripeGateway.CheckoutSession;
import com.example.JEE.integration.stripe.StripeGateway.ConnectedAccount;
import com.example.JEE.integration.stripe.StripeGateway.OnboardingLink;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

@Component
public class StripeRestGateway implements StripeGateway {
    private final RestClient restClient;
    private final StripeProperties properties;

    @Autowired
    public StripeRestGateway(StripeProperties properties) {
        this(properties, RestClient.builder());
    }

    StripeRestGateway(
            StripeProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder
                .baseUrl(properties.apiBaseUrl())
                .build();
    }

    @Override
    public ConnectedAccount createConnectedAccount(
            String country, String email, String idempotencyKey) {
        Map<String, Object> request = Map.of(
                "contact_email", email,
                "dashboard", "full",
                "identity", Map.of("country", country.toLowerCase(Locale.ROOT)),
                "configuration", Map.of(
                        "merchant", Map.of(
                                "capabilities", Map.of(
                                        "card_payments", Map.of("requested", true)))),
                "defaults", Map.of("responsibilities", Map.of(
                        "fees_collector", "stripe",
                        "losses_collector", "stripe")),
                "include", List.of("configuration.merchant", "identity", "requirements"));
        JsonNode response = postV2(
                "/v2/core/accounts", request, idempotencyKey);
        return account(response);
    }

    @Override
    public ConnectedAccount retrieveConnectedAccount(String accountId) {
        JsonNode response = execute(() -> restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/v2/core/accounts/{accountId}")
                        .queryParam("include[0]", "configuration.merchant")
                        .queryParam("include[1]", "requirements")
                        .build(accountId))
                .headers(headers -> addV2Headers(headers, null))
                .retrieve()
                .body(JsonNode.class));
        return account(response);
    }

    @Override
    public OnboardingLink createOnboardingLink(
            String accountId, String refreshUrl, String returnUrl, String idempotencyKey) {
        Map<String, Object> request = Map.of(
                "account", accountId,
                "use_case", Map.of(
                        "type", "account_onboarding",
                        "account_onboarding", Map.of(
                                "refresh_url", refreshUrl,
                                "return_url", returnUrl)));
        JsonNode response = postV2(
                "/v2/core/account_links", request, idempotencyKey);
        return new OnboardingLink(requiredText(response, "url"));
    }

    @Override
    public CheckoutSession createCheckoutSession(
            String connectedAccountId, CheckoutRequest request, String idempotencyKey) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("mode", "payment");
        form.add("customer_email", request.customerEmail());
        form.add("client_reference_id", request.invoiceId());
        form.add("success_url", request.successUrl());
        form.add("cancel_url", request.cancelUrl());
        form.add("line_items[0][quantity]", "1");
        form.add("line_items[0][price_data][currency]",
                request.currency().toLowerCase(Locale.ROOT));
        form.add("line_items[0][price_data][unit_amount]",
                Long.toString(request.amountMinor()));
        form.add("line_items[0][price_data][product_data][name]",
                "Invoice " + request.invoiceNumber());
        form.add("metadata[invoice_id]", request.invoiceId());
        form.add("metadata[payment_id]", request.paymentId());

        JsonNode response = post(
                "/v1/checkout/sessions", form, connectedAccountId, idempotencyKey);
        return new CheckoutSession(
                requiredText(response, "id"),
                requiredText(response, "url"),
                Instant.ofEpochSecond(requiredLong(response, "expires_at")));
    }

    private JsonNode post(
            String path,
            MultiValueMap<String, String> form,
            String connectedAccountId,
            String idempotencyKey) {
        return execute(() -> restClient.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .headers(headers -> {
                    addAuthorization(headers);
                    headers.set("Idempotency-Key", idempotencyKey);
                    if (connectedAccountId != null) {
                        headers.set("Stripe-Account", connectedAccountId);
                    }
                })
                .body(form)
                .retrieve()
                .body(JsonNode.class));
    }

    private JsonNode postV2(
            String path, Map<String, Object> body, String idempotencyKey) {
        return execute(() -> restClient.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> addV2Headers(headers, idempotencyKey))
                .body(body)
                .retrieve()
                .body(JsonNode.class));
    }

    private void addV2Headers(HttpHeaders headers, String idempotencyKey) {
        addAuthorization(headers);
        headers.set("Stripe-Version", properties.apiVersion());
        if (idempotencyKey != null) {
            headers.set("Idempotency-Key", idempotencyKey);
        }
    }

    private void addAuthorization(HttpHeaders headers) {
        if (properties.secretKey() == null || properties.secretKey().isBlank()) {
            throw new StripeIntegrationException(
                    "Stripe secret key is not configured (set STRIPE_SECRET_KEY)");
        }
        headers.setBearerAuth(properties.secretKey());
    }

    private JsonNode execute(java.util.function.Supplier<JsonNode> request) {
        try {
            JsonNode response = request.get();
            if (response == null || !response.isObject()) {
                throw new StripeIntegrationException("Stripe returned an invalid response");
            }
            return response;
        } catch (RestClientResponseException exception) {
            throw new StripeIntegrationException(
                    "Stripe API request failed with HTTP " + exception.getStatusCode().value(),
                    exception);
        } catch (RestClientException exception) {
            throw new StripeIntegrationException("Stripe API request failed", exception);
        }
    }

    private ConnectedAccount account(JsonNode response) {
        JsonNode merchantCapabilities = response.path("configuration")
                .path("merchant")
                .path("capabilities");
        JsonNode requirements = response.get("requirements");
        int outstandingRequirements = currentUserRequirementCount(requirements);
        return new ConnectedAccount(
                requiredText(response, "id"),
                "active".equals(merchantCapabilities.path("card_payments")
                        .path("status").asText()),
                "active".equals(merchantCapabilities.path("stripe_balance")
                        .path("payouts").path("status").asText()),
                outstandingRequirements == 0,
                outstandingRequirements);
    }

    private int currentUserRequirementCount(JsonNode requirements) {
        if (requirements == null) {
            throw new StripeIntegrationException(
                    "Stripe response is missing account requirements");
        }
        if (requirements.isNull()) {
            return 0;
        }
        JsonNode entries = requirements.get("entries");
        if (entries == null || !entries.isArray()) {
            throw new StripeIntegrationException(
                    "Stripe returned invalid connected-account requirements");
        }
        int count = 0;
        for (JsonNode entry : entries) {
            boolean awaitsUser = "user".equals(
                    entry.path("awaiting_action_from").asText());
            boolean eventuallyDue = "eventually_due".equals(
                    entry.path("minimum_deadline").path("status").asText());
            if (awaitsUser && !eventuallyDue) {
                count++;
            }
        }
        return count;
    }

    private String requiredText(JsonNode response, String field) {
        JsonNode value = response.get(field);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new StripeIntegrationException(
                    "Stripe response is missing a valid " + field);
        }
        return value.asText();
    }

    private long requiredLong(JsonNode response, String field) {
        JsonNode value = response.get(field);
        if (value == null || !value.canConvertToLong()) {
            throw new StripeIntegrationException(
                    "Stripe response is missing a valid " + field);
        }
        return value.asLong();
    }
}
