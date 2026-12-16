package com.vendora.cart.internal;

import com.vendora.account.UserRegistered;
import com.vendora.account.domain.User;
import com.vendora.cart.domain.Cart;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
public class UserRegisteredListener {

    private final CartRepository cartRepository;
    private final EntityManager entityManager;

    /** Plain synchronous listener: runs in the publisher's transaction and its exceptions reach the publisher. */
    @EventListener
    public void onUserRegistered(UserRegistered event) {
        Cart cart = new Cart();
        cart.setUser(entityManager.getReference(User.class, event.userId()));
        cart.setTotalPrice(BigDecimal.ZERO);
        cartRepository.save(cart);
    }
}
