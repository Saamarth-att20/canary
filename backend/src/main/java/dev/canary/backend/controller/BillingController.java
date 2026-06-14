package dev.canary.backend.controller;

import com.stripe.exception.SignatureVerificationException;
import dev.canary.backend.auth.AuthPrincipal;
import dev.canary.backend.billing.BillingService;
import dev.canary.backend.billing.Plan;
import dev.canary.backend.billing.StripeWebhookHandler;
import dev.canary.backend.dto.BillingDtos.BillingStatus;
import dev.canary.backend.dto.BillingDtos.CheckoutResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Billing API. Authenticated endpoints read the tenant from the token; the Stripe
 * webhook is public (Stripe calls it) but signature-verified.
 *
 * Postgres-only.
 *
 * @author Saamarth Attray
 */
@RestController
@RequestMapping("/api/v1/billing")
@Profile("postgres")
public class BillingController {

    private static final Logger log = LoggerFactory.getLogger(BillingController.class);

    private final BillingService billing;
    private final StripeWebhookHandler webhookHandler;
    private final dev.canary.backend.audit.AuditService audit;

    public BillingController(BillingService billing, StripeWebhookHandler webhookHandler,
                             dev.canary.backend.audit.AuditService audit) {
        this.billing = billing;
        this.webhookHandler = webhookHandler;
        this.audit = audit;
    }

    public record CheckoutRequest(String plan) {}

    @GetMapping("/status")
    public BillingStatus status(@AuthenticationPrincipal AuthPrincipal me) {
        return billing.status(me.tenantId());
    }

    @PostMapping("/checkout")
    public CheckoutResponse checkout(
        @AuthenticationPrincipal AuthPrincipal me,
        @RequestBody CheckoutRequest req,
        jakarta.servlet.http.HttpServletRequest http
    ) {
        Plan target = Plan.valueOf(req.plan());
        CheckoutResponse res = billing.startCheckout(me.tenantId(), me.userId(), target);
        audit.success(me.tenantId(), me.userId(), "BILLING_PLAN_CHANGE", target.name(),
            dev.canary.backend.audit.ClientIp.from(http));
        return res;
    }

    /**
     * Stripe webhook receiver. Public (Stripe has no JWT) but every payload is
     * signature-verified inside the handler. Must be added to the security
     * permit-list.
     */
    @PostMapping("/webhook")
    public ResponseEntity<String> webhook(
        @RequestBody String payload,
        @RequestHeader(value = "Stripe-Signature", required = false) String signature
    ) {
        try {
            boolean processed = webhookHandler.handle(payload, signature);
            return ResponseEntity.ok(processed ? "processed" : "ignored");
        } catch (SignatureVerificationException e) {
            log.warn("Rejected Stripe webhook with bad signature");
            return ResponseEntity.status(400).body("invalid signature");
        } catch (Exception e) {
            log.error("Error handling Stripe webhook", e);
            return ResponseEntity.status(500).body("error");
        }
    }
}
