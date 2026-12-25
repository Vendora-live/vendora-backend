package com.vendora.payment.internal.iyzico;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vendora.payment.PaymentProviderException;
import com.vendora.payment.RefundOutcome;
import com.vendora.payment.domain.PaymentProvider;
import com.vendora.payment.internal.CloseResult;
import com.vendora.payment.internal.PaymentGateway;
import com.vendora.payment.internal.PaymentStart;
import com.vendora.payment.internal.ProviderNotification;
import com.vendora.payment.internal.ProviderPayment;
import com.vendora.payment.internal.ProviderPayment.Status;
import com.vendora.payment.internal.RefundCommand;
import com.vendora.payment.internal.StartedPayment;
import com.vendora.shared.exception.BaseException;
import com.vendora.shared.exception.ErrorMessage;
import com.vendora.shared.exception.MessageType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;

/**
 * iyzico Checkout Form: the buyer pays on iyzico's page, known by its token. Exists only when the keys are set.
 * Unlike Stripe, a page cannot be closed and a repeated refund really refunds twice (tried in the sandbox).
 */
@Slf4j
@Component
@ConditionalOnExpression("!'${iyzico.api-key:}'.isBlank()")
public class IyzicoGateway implements PaymentGateway {

    private static final String START = "/payment/iyzipos/checkoutform/initialize/auth/ecom";
    private static final String RESULT = "/payment/iyzipos/checkoutform/auth/ecom/detail";
    private static final String REFUND = "/v2/payment/refund";
    private static final String REPORT = "/v2/reporting/payment/details";
    private static final String NOT_PAID_YET = "5122";
    private static final String UNKNOWN_TOKEN = "5124";
    /** iyzico insists on an identity number; we never ask buyers for theirs. Decide again before going live. */
    private static final String NO_IDENTITY_NUMBER = "11111111111";

    private final IyzicoClient iyzico;
    private final ObjectMapper json;
    private final String callbackUrl;

    public IyzicoGateway(@Value("${iyzico.api-key:}") String apiKey,
                         @Value("${iyzico.secret-key:}") String secretKey,
                         @Value("${iyzico.base-url}") String baseUrl,
                         @Value("${app.backend.base-url}") String backendUrl,
                         ObjectMapper json) {
        this.iyzico = new IyzicoClient(apiKey, secretKey, baseUrl, json);
        this.json = json;
        this.callbackUrl = backendUrl + "/api/payments/iyzico/callback";
    }

    @Override
    public PaymentProvider provider() {
        return PaymentProvider.IYZICO;
    }

    // ── paying ───────────────────────────────────────────────────────────────

    @Override
    public StartedPayment start(PaymentStart request) {
        JsonNode answer = iyzico.post(START, checkoutForm(request));
        if (!isSuccess(answer)) {
            throw refused(answer);
        }
        return new StartedPayment(answer.path("token").asText(), answer.path("paymentPageUrl").asText(), null,
                Duration.ofSeconds(answer.path("tokenExpireTime").asLong(1800)));
    }

    private ObjectNode checkoutForm(PaymentStart request) {
        String reference = "order-" + request.orderId();
        String price = request.amount().toPlainString();
        PaymentStart.Buyer buyer = request.buyer();

        ObjectNode form = json.createObjectNode()
                .put("locale", "tr")
                .put("conversationId", reference)
                .put("basketId", reference)
                .put("price", price)
                .put("paidPrice", price)
                .put("currency", request.currency())
                .put("paymentGroup", "PRODUCT")
                .put("callbackUrl", callbackUrl);
        form.putArray("enabledInstallments").add(1); // instalments can add interest: not the order's price any more
        form.putObject("buyer")
                .put("id", buyer.id().toString())
                .put("name", orDash(buyer.firstName()))
                .put("surname", orDash(buyer.lastName()))
                .put("identityNumber", NO_IDENTITY_NUMBER)
                .put("email", buyer.email())
                .put("registrationAddress", buyer.address())
                .put("city", buyer.city())
                .put("country", "Turkey");
        for (String address : new String[]{"shippingAddress", "billingAddress"}) {
            form.putObject(address)
                    .put("contactName", orDash(buyer.firstName()) + " " + orDash(buyer.lastName()))
                    .put("address", buyer.address())
                    .put("city", buyer.city())
                    .put("country", "Turkey");
        }
        form.putArray("basketItems").addObject() // one line, like on Stripe: item prices do not know the coupon
                .put("id", reference)
                .put("name", "Order #" + request.orderId())
                .put("category1", "Order")
                .put("itemType", "PHYSICAL")
                .put("price", price);
        return form;
    }

    private static String orDash(String name) {
        return name == null || name.isBlank() ? "-" : name;
    }

    @Override
    public ProviderPayment fetch(String token) {
        JsonNode answer = iyzico.post(RESULT, json.createObjectNode().put("locale", "tr").put("token", token));
        if (answer.hasNonNull("paymentStatus")) {
            return new ProviderPayment(statusOf(answer), token, answer.path("paymentId").asText(null),
                    decimal(answer.path("paidPrice")), answer.path("currency").asText(null), null);
        }
        return switch (answer.path("errorCode").asText()) {
            case NOT_PAID_YET -> new ProviderPayment(Status.OPEN, token, null, null, null, null);
            case UNKNOWN_TOKEN -> ProviderPayment.closed(token);
            default -> throw refused(answer);
        };
    }

    /**
     * A started 3-D Secure or bank transfer stays OPEN, not PROCESSING: buyers walk away from those, and the
     * order must still be cancellable. If the money comes later it is refunded.
     */
    private static Status statusOf(JsonNode answer) {
        return switch (answer.path("paymentStatus").asText()) {
            case "SUCCESS" -> switch (answer.path("fraudStatus").asInt(1)) {
                case 1 -> Status.PAID;
                case 0 -> Status.PROCESSING; // under review at iyzico
                default -> Status.CLOSED;
            };
            case "FAILURE" -> Status.CLOSED;
            default -> Status.OPEN;
        };
    }

    private static BigDecimal decimal(JsonNode number) {
        return number.isMissingNode() || number.isNull() ? null : new BigDecimal(number.asText());
    }

    /** iyzico has no such call; the page runs out by itself. */
    @Override
    public CloseResult close(String token) {
        return CloseResult.CANNOT_CLOSE;
    }

    // ── refund ───────────────────────────────────────────────────────────────

    /** Our key travels as conversationId; iyzico does not use it, but lists it, so we can look before sending. */
    @Override
    public RefundOutcome refund(RefundCommand command) {
        try {
            RefundOutcome earlier = findRefund(command);
            if (earlier != null) {
                return earlier;
            }
            JsonNode answer = iyzico.post(REFUND, json.createObjectNode()
                    .put("locale", "tr")
                    .put("conversationId", command.idempotencyKey())
                    .put("paymentId", command.chargeRef())
                    .put("price", command.amount().toPlainString())
                    .put("currency", "TRY"));
            if (isSuccess(answer)) {
                return RefundOutcome.succeeded(answer.path("refundHostReference").asText(null));
            }
            String reason = "iyzico error " + answer.path("errorCode").asText();
            if (answer.path("retryable").asBoolean()) {
                return RefundOutcome.unknown(reason);
            }
            // "More than was paid" can also mean: the same refund, sent at the same moment, was faster.
            RefundOutcome parallel = findRefund(command);
            return parallel != null ? parallel : RefundOutcome.rejected(reason);
        } catch (PaymentProviderException e) {
            return RefundOutcome.unknown(e.getMessage());
        }
    }

    /** Null when iyzico clearly has no refund with this key. */
    private RefundOutcome findRefund(RefundCommand command) {
        JsonNode report = iyzico.get(REPORT, "paymentId=" + URLEncoder.encode(command.chargeRef(), StandardCharsets.UTF_8));
        if (!isSuccess(report)) {
            throw refused(report);
        }
        for (JsonNode payment : report.path("payments")) {
            for (JsonNode item : payment.path("itemTransactions")) {
                for (JsonNode refund : item.path("refunds")) {
                    if (command.idempotencyKey().equals(refund.path("refundConversationId").asText())
                            && refund.path("refundStatus").asInt() == 1) {
                        return RefundOutcome.succeeded(refund.path("refundTxId").asText());
                    }
                }
            }
        }
        return null;
    }

    // ── webhook ──────────────────────────────────────────────────────────────

    /**
     * Never trusted, only a hint to look: iyzico signs webhooks only after they switched it on for the account.
     * A signature that is there must be right.
     */
    @Override
    public ProviderNotification parseWebhook(String body, Map<String, String> headers) {
        JsonNode event;
        try {
            event = json.readTree(body);
        } catch (JsonProcessingException e) {
            throw invalidWebhook("not an iyzico event");
        }
        String signature = headers.get("X-IYZ-SIGNATURE-V3");
        if (signature != null && !MessageDigest.isEqual(expectedSignature(event).getBytes(StandardCharsets.UTF_8),
                signature.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))) {
            throw invalidWebhook("wrong signature");
        }
        String token = event.path("token").asText("");
        return token.isEmpty() ? ProviderNotification.ignored() : ProviderNotification.look(token);
    }

    private String expectedSignature(JsonNode event) {
        StringBuilder text = new StringBuilder(iyzico.secretKey());
        for (String field : new String[]{"iyziEventType", "iyziPaymentId", "token", "paymentConversationId", "status"}) {
            text.append(event.path(field).asText(""));
        }
        return iyzico.sign(text.toString());
    }

    // ── answers ──────────────────────────────────────────────────────────────

    private static boolean isSuccess(JsonNode answer) {
        return "success".equals(answer.path("status").asText());
    }

    private PaymentProviderException refused(JsonNode answer) {
        log.warn("[iyzico] error {}: {}", answer.path("errorCode").asText(), answer.path("errorMessage").asText());
        return PaymentProviderException.refused(provider(), null);
    }

    private static BaseException invalidWebhook(String why) {
        return new BaseException(new ErrorMessage(MessageType.PAYMENT_WEBHOOK_INVALID, why));
    }
}
