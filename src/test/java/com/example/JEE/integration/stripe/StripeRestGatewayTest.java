package com.example.JEE.integration.stripe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.JEE.integration.stripe.StripeGateway.CheckoutRequest;
import com.example.JEE.integration.stripe.StripeGateway.CheckoutSession;
import java.time.Instant;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class StripeRestGatewayTest {
    @Test
    void createsDirectCheckoutSessionWithConnectedAccountAndIdempotencyHeaders() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        StripeRestGateway gateway = new StripeRestGateway(
                new StripeProperties(
                        "sk_test_key",
                        "https://api.stripe.com",
                        "https://example.com/connect/return",
                        "https://example.com/connect/refresh",
                        "https://example.com/payment/success?session_id={CHECKOUT_SESSION_ID}",
                        "https://example.com/payment/cancel",
                        "2026-11-18.endive"),
                builder);

        server.expect(requestTo("https://api.stripe.com/v1/checkout/sessions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer sk_test_key"))
                .andExpect(header("Stripe-Account", "acct_connected"))
                .andExpect(header("Idempotency-Key", "checkout-stable-key"))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("metadata%5Bpayment_id%5D=payment-123")))
                .andRespond(withSuccess(
                        """
                        {
                          "id": "cs_test_123",
                          "url": "https://checkout.stripe.test/session",
                          "expires_at": 1795860000
                        }
                        """,
                        MediaType.APPLICATION_JSON));

        CheckoutSession session = gateway.createCheckoutSession(
                "acct_connected",
                new CheckoutRequest(
                        "invoice-123",
                        "INV-001",
                        "payment-123",
                        "customer@example.com",
                        2500,
                        "USD",
                        "https://example.com/payment/success?session_id={CHECKOUT_SESSION_ID}",
                        "https://example.com/payment/cancel"),
                "checkout-stable-key");

        assertEquals("cs_test_123", session.id());
        assertEquals("https://checkout.stripe.test/session", session.url());
        assertEquals(Instant.ofEpochSecond(1795860000), session.expiresAt());
        server.verify();
    }

    @Test
    void createsManagedRiskV2Account() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        StripeRestGateway gateway = new StripeRestGateway(
                new StripeProperties(
                        "sk_test_key",
                        "https://api.stripe.com",
                        "https://example.com/connect/return",
                        "https://example.com/connect/refresh",
                        "https://example.com/payment/success",
                        "https://example.com/payment/cancel",
                        "2026-11-18.endive"),
                builder);

        server.expect(requestTo("https://api.stripe.com/v2/core/accounts"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer sk_test_key"))
                .andExpect(header("Stripe-Version", "2026-11-18.endive"))
                .andExpect(header("Idempotency-Key", "connect-account-key"))
                .andExpect(content().json(
                        """
                        {
                          "contact_email": "merchant@example.com",
                          "dashboard": "full",
                          "identity": {"country": "us"},
                          "configuration": {
                            "merchant": {
                              "capabilities": {
                                "card_payments": {"requested": true}
                              }
                            }
                          },
                          "defaults": {
                            "responsibilities": {
                              "fees_collector": "stripe",
                              "losses_collector": "stripe"
                            }
                          },
                          "include": [
                            "configuration.merchant",
                            "identity",
                            "requirements"
                          ]
                        }
                        """,
                        true))
                .andRespond(withSuccess(
                        """
                        {
                          "id": "acct_123",
                          "configuration": {
                            "merchant": {
                              "capabilities": {
                                "card_payments": {"status": "pending"},
                                "stripe_balance": {
                                  "payouts": {"status": "pending"}
                                }
                              }
                            }
                          },
                          "requirements": {
                            "entries": [
                              {
                                "awaiting_action_from": "user",
                                "minimum_deadline": {"status": "currently_due"}
                              }
                            ]
                          }
                        }
                        """,
                        MediaType.APPLICATION_JSON));

        StripeGateway.ConnectedAccount account = gateway.createConnectedAccount(
                "US", "merchant@example.com", "connect-account-key");

        assertEquals("acct_123", account.id());
        assertEquals(1, account.outstandingRequirementsCount());
        server.verify();
    }

    @Test
    void doesNotBlockReadinessOnEventuallyDueRequirements() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        StripeRestGateway gateway = new StripeRestGateway(
                new StripeProperties(
                        "sk_test_key",
                        "https://api.stripe.com",
                        "https://example.com/connect/return",
                        "https://example.com/connect/refresh",
                        "https://example.com/payment/success",
                        "https://example.com/payment/cancel",
                        "2026-11-18.endive"),
                builder);

        server.expect(requestTo(Matchers.startsWith(
                        "https://api.stripe.com/v2/core/accounts/acct_123?")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        """
                        {
                          "id": "acct_123",
                          "configuration": {
                            "merchant": {
                              "capabilities": {
                                "card_payments": {"status": "active"},
                                "stripe_balance": {
                                  "payouts": {"status": "active"}
                                }
                              }
                            }
                          },
                          "requirements": {
                            "entries": [
                              {
                                "awaiting_action_from": "user",
                                "minimum_deadline": {"status": "eventually_due"}
                              }
                            ]
                          }
                        }
                        """,
                        MediaType.APPLICATION_JSON));

        StripeGateway.ConnectedAccount account =
                gateway.retrieveConnectedAccount("acct_123");

        assertTrue(account.chargesEnabled());
        assertTrue(account.payoutsEnabled());
        assertTrue(account.detailsSubmitted());
        assertEquals(0, account.outstandingRequirementsCount());
        server.verify();
    }

    @Test
    void createsV2HostedOnboardingLink() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        StripeRestGateway gateway = new StripeRestGateway(
                new StripeProperties(
                        "sk_test_key",
                        "https://api.stripe.com",
                        "https://example.com/connect/return",
                        "https://example.com/connect/refresh",
                        "https://example.com/payment/success",
                        "https://example.com/payment/cancel",
                        "2026-11-18.endive"),
                builder);

        server.expect(requestTo("https://api.stripe.com/v2/core/account_links"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer sk_test_key"))
                .andExpect(header("Stripe-Version", "2026-11-18.endive"))
                .andExpect(header("Idempotency-Key", "onboarding-link-key"))
                .andExpect(content().json(
                        """
                        {
                          "account": "acct_123",
                          "use_case": {
                            "type": "account_onboarding",
                            "account_onboarding": {
                              "refresh_url": "https://example.com/connect/refresh",
                              "return_url": "https://example.com/connect/return"
                            }
                          }
                        }
                        """,
                        true))
                .andRespond(withSuccess(
                        """
                        {"url":"https://connect.stripe.test/onboarding"}
                        """,
                        MediaType.APPLICATION_JSON));

        StripeGateway.OnboardingLink link = gateway.createOnboardingLink(
                "acct_123",
                "https://example.com/connect/refresh",
                "https://example.com/connect/return",
                "onboarding-link-key");

        assertEquals("https://connect.stripe.test/onboarding", link.url());
        server.verify();
    }

    @Test
    void retrievesV2AccountReadiness() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        StripeRestGateway gateway = new StripeRestGateway(
                new StripeProperties(
                        "sk_test_key",
                        "https://api.stripe.com",
                        "https://example.com/connect/return",
                        "https://example.com/connect/refresh",
                        "https://example.com/payment/success",
                        "https://example.com/payment/cancel",
                        "2026-11-18.endive"),
                builder);

        server.expect(requestTo(Matchers.startsWith(
                        "https://api.stripe.com/v2/core/accounts/acct_123?")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer sk_test_key"))
                .andExpect(header("Stripe-Version", "2026-11-18.endive"))
                .andRespond(withSuccess(
                        """
                        {
                          "id": "acct_123",
                          "configuration": {
                            "merchant": {
                              "capabilities": {
                                "card_payments": {"status": "active"},
                                "stripe_balance": {
                                  "payouts": {"status": "active"}
                                }
                              }
                            }
                          },
                          "requirements": {"entries": []}
                        }
                        """,
                        MediaType.APPLICATION_JSON));

        StripeGateway.ConnectedAccount account =
                gateway.retrieveConnectedAccount("acct_123");

        assertTrue(account.chargesEnabled());
        assertTrue(account.payoutsEnabled());
        assertTrue(account.detailsSubmitted());
        assertEquals(0, account.outstandingRequirementsCount());
        server.verify();
    }
}
