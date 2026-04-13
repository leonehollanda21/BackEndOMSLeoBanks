package com.leobanksoms.domain.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Entidade de domínio que representa uma Ordem de Investimento no OMS.
 *
 * Criada como um POJO simples (sem anotações JPA/Hibernate),
 * pois o acesso ao banco é feito via JdbcTemplate de alta performance.
 */
public class Order {

    private UUID id;
    private UUID accountId;
    private String assetId;
    private BigDecimal quantity;
    private BigDecimal unitPrice;
    private BigDecimal totalAmount;   // computado pelo banco (generated column)
    private OrderType orderType;
    private OrderStatus status;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    // ─────────────── Construtores ───────────────

    public Order() {}

    /**
     * Factory method — cria uma ordem nova com status inicial PENDING_FUNDS.
     */
    public static Order newOrder(UUID accountId,
                                  String assetId,
                                  BigDecimal quantity,
                                  BigDecimal unitPrice,
                                  OrderType orderType) {
        Order order = new Order();
        order.id        = UUID.randomUUID();
        order.accountId = accountId;
        order.assetId   = assetId;
        order.quantity  = quantity;
        order.unitPrice = unitPrice;
        order.orderType = orderType;
        order.status    = OrderStatus.PENDING_FUNDS;
        order.createdAt = OffsetDateTime.now();
        order.updatedAt = OffsetDateTime.now();
        return order;
    }

    // ─────────────── Getters / Setters ───────────────

    public UUID getId()                        { return id; }
    public void setId(UUID id)                 { this.id = id; }

    public UUID getAccountId()                 { return accountId; }
    public void setAccountId(UUID accountId)   { this.accountId = accountId; }

    public String getAssetId()                 { return assetId; }
    public void setAssetId(String assetId)     { this.assetId = assetId; }

    public BigDecimal getQuantity()            { return quantity; }
    public void setQuantity(BigDecimal q)      { this.quantity = q; }

    public BigDecimal getUnitPrice()           { return unitPrice; }
    public void setUnitPrice(BigDecimal p)     { this.unitPrice = p; }

    public BigDecimal getTotalAmount()         { return totalAmount; }
    public void setTotalAmount(BigDecimal t)   { this.totalAmount = t; }

    public OrderType getOrderType()            { return orderType; }
    public void setOrderType(OrderType t)      { this.orderType = t; }

    public OrderStatus getStatus()             { return status; }
    public void setStatus(OrderStatus status)  { this.status = status; }

    public OffsetDateTime getCreatedAt()       { return createdAt; }
    public void setCreatedAt(OffsetDateTime d) { this.createdAt = d; }

    public OffsetDateTime getUpdatedAt()       { return updatedAt; }
    public void setUpdatedAt(OffsetDateTime d) { this.updatedAt = d; }
}
