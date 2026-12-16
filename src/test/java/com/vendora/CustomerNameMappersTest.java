package com.vendora;

import com.vendora.order.dto.DtoOrder;
import com.vendora.catalog.dto.DtoProductQuestion;
import com.vendora.refund.dto.DtoRefundResponse;
import com.vendora.account.domain.User;
import com.vendora.catalog.domain.Product;
import com.vendora.catalog.domain.ProductQuestion;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.refund.domain.RefundRequest;
import com.vendora.catalog.internal.ProductMapper;
import com.vendora.catalog.internal.ProductQuestionMapper;
import com.vendora.order.internal.OrderMapper;
import com.vendora.refund.internal.RefundRequestMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class CustomerNameMappersTest {

    private User user(String email) {
        User u = new User();
        u.setId(1L);
        u.setEmail(email);
        return u;
    }

    private Product product() {
        Product p = new Product();
        p.setId(2L);
        p.setName("Blue Mug");
        return p;
    }

    @Test
    void order_customer_name_is_masked() {
        Order order = new Order();
        order.setUser(user("furkan.demirci@gmail.com"));

        DtoOrder dto = new OrderMapper(mock(ProductMapper.class)).toDto(order);

        assertEquals("F*** D***", dto.getCustomerName());
        assertFalse(dto.getCustomerName().contains("@"));
    }

    @Test
    void order_without_user_has_null_customer_name() {
        assertNull(new OrderMapper(mock(ProductMapper.class)).toDto(new Order()).getCustomerName());
    }

    @Test
    void refund_customer_name_is_masked() {
        Order sub = new Order();
        sub.setId(5L);
        OrderItem item = new OrderItem();
        item.setId(6L);
        item.setProduct(product());
        RefundRequest refund = new RefundRequest();
        refund.setUser(user("furkan.demirci@gmail.com"));
        refund.setSubOrder(sub);
        refund.setOrderItem(item);

        DtoRefundResponse dto = new RefundRequestMapper().toDto(refund);

        assertEquals("F*** D***", dto.getCustomerName());
        assertFalse(dto.getCustomerName().contains("@"));
    }

    @Test
    void question_customer_name_is_masked() {
        ProductQuestion q = new ProductQuestion();
        q.setProduct(product());
        q.setAskedBy(user("furkan.demirci@gmail.com"));

        DtoProductQuestion dto = new ProductQuestionMapper().toDto(q);

        assertEquals("F*** D***", dto.getCustomerName());
        assertFalse(dto.getCustomerName().contains("@"));
    }
}
