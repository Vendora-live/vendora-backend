package com.vendora.shared.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum MessageType {

    // Auth
    REFRESH_TOKEN_IS_EXPIRED("1009", "Refresh token is expired or revoked, please login the system again.", HttpStatus.UNAUTHORIZED),
    REFRESH_TOKEN_REUSE_DETECTED("1099", "Security alert: suspicious activity detected. All sessions have been terminated. Please login again.", HttpStatus.UNAUTHORIZED),
    USER_NOT_FOUND("1001", "With this ID user not found"),
    USER_NOT_FOUND_BY_EMAIL("1002", "With this email user not found"),
    EMAIL_ALREADY_EXISTS("1008", "This email already registered in the system."),
    REFRESH_TOKEN_NOT_FOUND("1003", "Refresh token not found.", HttpStatus.UNAUTHORIZED),
    INVALID_EMAIL_OR_PASSWORD("1004", "Password or Email is incorrect. Please check the authentication information."),
    ACCOUNT_IS_NOT_VERIFIED("1005", "Your account is not verified yet please verify your account before login."),
    SAME_PASSWORD("1006", "Your new password must not be the same as the old password."),
    UNAUTHORIZED("1007", "You do not have the authority to perform this function."),

    // VerificationToken
    INVALID_VERIFICATION_TOKEN("1007", "Invalid verification token!"),
    TOKEN_HAS_EXPIRED("1008", "Token has expired!"),
    TOKEN_HAS_ALREADY_BEEN_USED("1009", "Token has already been used."),

    // Corporate Upgrade Request
    UPGRADE_ALREADY_REQUESTED("1008", "You already have a request in pending status."),
    UPGRADE_REQUEST_NOT_FOUND("1009", "The user's request for a corporate account could not be found."),
    UPGRADE_REQUEST_NOT_FOUND_BY_ID("1010", "The user's request for a corporate account could not be found with this ID."),
    UPGRADE_REQUEST_NOT_FOUND_BY_EMAIL("1011", "The user's request for a corporate account could not be found with this email."),
    NOT_PENDING_REQUEST("1012", "Only requests with a pending status can be evaluated"),

    // Customer Profile
    PROFILE_NOT_FOUND("1013", "User profile not found. Please update your profile information."),
    CAN_NOT_DOWN_GRADE("1014", "You can not downgrade your package"),

    // Address
    ADDRESS_NOT_FOUND("1015", "Address not found for this user!"),
    ADDRESS_USER_MISMATCH("1016", "This address is not your address, you can not select that address for delivery address"),

    // Category
    CATEGORY_NOT_FOUND("2001", "Selected category not found."),
    PARENT_NOT_FOUND("2006", "No selected parent category was found!"),
    CHILD_CAT_EXISTS("2004", "This category has children categories, first delete these!"),

    // Product
    PRODUCT_NOT_FOUND("3001", "Product not found!"),
    SKU_ALREADY_EXISTS("3005", "This SKU is already exists! Please change the SKU value for this product."),
    UNAUTHORIZED_TRANSACTION("3007", "This product does not belong in your store!"),
    INSUFFICIENT_STOCK("3008", "This product is out of stock!"),
    IMAGE_NOT_FOUND("3009", "Product image not found!"),
    INVALID_IMAGE_TYPE("3010", "Only JPEG, PNG, and WebP images are allowed."),
    IMAGE_STORE_FAILED("3011", "Failed to store the uploaded image."),
    PRODUCT_IMAGE_LIMIT("3012", "A product can have at most 6 images."),

    // Store
    STORE_NOT_FOUND("4001", "Store not found!"),
    OWNER_NOT_FOUND("4002", "The owner of this store could not be found."),
    STORE_CORPORATE_AUTH("4003", "Only Corporate users can create a store!"),
    STORE_OWNER_MISMATCH("4004", "You are not owner of this store!"),

    // Cart
    ITEM_NOT_FOUND("5001", "Item not found in this cart."),
    CART_IS_EMPTY("5002", "The current cart is empty!"),

    // Order
    ORDER_NOT_FOUND("6001", "Order not found!"),
    ORDER_CANNOT_BE_CANCELLED("6002", "This order can not be cancelled"),
    ORDER_ALREADY_CANCELLED("6003", "Order is already cancelled"),
    ORDER_ITEM_NOT_FOUND("6004", "Order item not found in this order"),
    ORDER_TRANSITION_NOT_ALLOWED("6005", "This order status change is not allowed"),

    // Payment
    PAYMENT_ALREADY_COMPLETED("7001", "Payment is already completed"),
    NO_PAYMENT_FOUND_FOR_THIS_ORDER("7002", "No payment found for this order"),
    NO_PAYMENT_FOUND("7003", "No payment found for this order"),
    PAYMENT_ALREADY_EXISTS("7004", "Payment for this order is already exists!"),
    PAYMENT_FAILED("7005", "ERROR: Payment failed for this order."),
    PAYMENT_PROVIDER_UNAVAILABLE("7006", "The payment provider is not available right now. Please try again shortly.", HttpStatus.SERVICE_UNAVAILABLE),
    PAYMENT_WEBHOOK_INVALID("7007", "Invalid payment notification."),
    PAYMENT_METHOD_NOT_AVAILABLE("7008", "This payment method is not available."),

    // Shipment
    SHIPMENT_NOT_FOUND_FOR_TR_NUM("8001", "Shipment not found for this tracking number"),
    SHIPMENT_NOT_FOUND("8002", "Shipment not found!"),
    SHIPMENT_NOT_FOUND_FOR_ORDER_ID("8006","Not shipment found for this order number"),
    SHIPMENT_FOR_NOT_CHILD_ORDER("8003", "The order creation process must be done via the Child Order, not the Master Order."),
    ORDER_NOT_PAID("8004", "Only orders with confirmed payment can be shipped!"),
    SHIPMENT_TRACK_NOT_FOUND("8005", "Shipment track id not found!"),
    SHIPMENT_CAN_NOT_CANCEL("8007", "Orders that have been dispatched or delivered cannot be cancelled. The return process must be initiated."),

    // Review
    REVIEW_NOT_FOUND("9001", "Review not found!"),
    REVIEW_OWNER_IS_DIFFERENT("9002", "You are able to delete just your own reviews"),
    USER_ALREADY_REVIEWED_PRODUCT("9003", "You already reviewed this product."),
    CAN_NOT_REVIEW_THIS_PRODUCT("9004", "To be able to review this product, you must have purchased and received it."),

    // Wishlist
    WISHLIST_ALREADY_EXISTS("11001", "This product is already in your wishlist."),
    WISHLIST_ITEM_NOT_FOUND("11002", "Wishlist item not found."),
    WISHLIST_ITEM_NOT_OWNED("11003", "This wishlist item does not belong to you."),

    // Coupon
    COUPON_NOT_FOUND("12001", "Coupon not found."),
    COUPON_EXPIRED("12002", "This coupon has expired."),
    COUPON_USAGE_LIMIT_REACHED("12003", "This coupon has reached its usage limit."),
    COUPON_ALREADY_USED("12004", "You have already used this coupon."),
    COUPON_MIN_ORDER_NOT_MET("12005", "Minimum order amount not met for this coupon."),
    COUPON_INACTIVE("12006", "This coupon is no longer active."),
    COUPON_CODE_EXISTS("12007", "A coupon with this code already exists."),
    COUPON_NOT_OWNED("12008", "This coupon does not belong to your store."),

    // Chat History
    CHAT_NOT_FOUND("9501", "Chat history not found!"),

    // Refund
    REFUND_REQUEST_NOT_FOUND("10001", "Refund request not found!"),
    REFUND_WINDOW_EXPIRED("10002", "Refund request window has expired. Refunds must be requested within 7 days of delivery."),
    REFUND_NOT_DELIVERED("10003", "Refund can only be requested for delivered orders."),
    REFUND_ALREADY_EXISTS("10004", "A refund request already exists for this item."),
    REFUND_NOT_PENDING("10005", "Only pending refund requests can be approved or rejected."),
    REFUND_STORE_MISMATCH("10006", "This refund request does not belong to your store."),
    REFUND_STRIPE_FAILED("10007", "Stripe refund processing failed."),
    REFUND_NOT_ITEM_OWNER("10008", "This order item does not belong to you."),
    REFUND_EXCEEDS_PAYMENT("10009", "The refund is larger than what is left of the payment"),

    // Questions
    QUESTION_NOT_FOUND("11001", "Question not found."),
    QUESTION_ALREADY_ANSWERED("11002", "This question has already been answered."),
    QUESTION_STORE_MISMATCH("11003", "This question does not belong to your store."),

    // Store Review
    STORE_REVIEW_NOT_FOUND("13001", "Store review not found!"),
    STORE_ALREADY_REVIEWED("13002", "You have already reviewed this store."),
    CAN_NOT_REVIEW_THIS_STORE("13003", "To review a store, you must have received an order from it."),

    // Bulk Import
    BULK_IMPORT_INVALID_FILE("14001", "Invalid or empty CSV file."),
    BULK_IMPORT_INVALID_HEADER("14002", "CSV header is invalid. Expected: name,sku,description,unitPrice,stockQuantity,categoryId"),

    // 2FA
    TWO_FACTOR_INVALID_CODE("15001", "Invalid or expired 2FA code."),
    TWO_FACTOR_NOT_ENABLED("15002", "2FA is not enabled for this account."),
    TWO_FACTOR_ALREADY_ENABLED("15003", "2FA is already enabled for this account."),
    TWO_FACTOR_PENDING_TOKEN_INVALID("15004", "Invalid or expired 2FA session. Please log in again."),
    TWO_FACTOR_NOT_SETUP("15005", "2FA has not been set up yet. Please set up 2FA first."),
    TOO_MANY_ATTEMPTS("15006", "Too many failed attempts. Please try again in 5 minutes.", HttpStatus.TOO_MANY_REQUESTS),

    // Google sign-in / web handoff
    GOOGLE_TOKEN_INVALID("16001", "Invalid Google sign-in token."),
    HANDOFF_CODE_INVALID("16002", "This link is invalid or has expired. Please sign in again."),

    // General
    GENERAL_EXCEPTION("9999", "A general error occur.");

    final String code;

    final String message;

    /** HTTP status sent to clients; 400 unless the constant says otherwise. */
    final HttpStatus status;

    MessageType(String code, String message) {
        this(code, message, HttpStatus.BAD_REQUEST);
    }

    MessageType(String code, String message, HttpStatus status) {
        this.code = code;
        this.message = message;
        this.status = status;
    }
}
