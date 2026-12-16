package com.vendora.order.internal;

import com.vendora.order.dto.DtoOrder;
import com.vendora.order.dto.DtoOrderItem;
import com.vendora.order.domain.Order;
import com.vendora.order.domain.OrderItem;
import com.vendora.account.ReviewerName;
import com.vendora.catalog.internal.ProductMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

@Component
@RequiredArgsConstructor
public class OrderMapper {

    private final ProductMapper productMapper;

    public DtoOrder toDto(Order order) {
        if (order == null) return null;

        DtoOrder dto = new DtoOrder();
        BeanUtils.copyProperties(order, dto);

        dto.setItems(new ArrayList<>());
        dto.setSubOrders(new ArrayList<>());

        if (order.getOrderItems() != null) {
            order.getOrderItems().forEach(oi -> dto.getItems().add(toItemDto(oi)));
        }

        if (order.getSubOrders() != null) {
            order.getSubOrders().forEach(sub -> dto.getSubOrders().add(toDto(sub)));
        }

        if (order.getStore() != null) {
            dto.setStoreId(order.getStore().getId());
            dto.setStoreName(order.getStore().getName());
        }

        if (order.getParentOrder() != null) {
            dto.setParentOrderId(order.getParentOrder().getId());
        }

        if (order.getAddress() != null) {
            dto.setFullAddress(order.getAddress().getFullAddress());
        }

        if (order.getUser() != null) {
            dto.setCustomerName(ReviewerName.of(order.getUser()));
        }

        return dto;
    }

    public DtoOrderItem toItemDto(OrderItem oi) {
        DtoOrderItem dto = new DtoOrderItem();
        dto.setId(oi.getId());
        dto.setQuantity(oi.getQuantity());
        dto.setPrice(oi.getPrice());
        dto.setProductId(oi.getProduct().getId());
        dto.setProductName(oi.getProduct().getName());
        dto.setProductImageUrl(productMapper.getPrimaryImageUrl(oi.getProduct()));
        return dto;
    }
}
