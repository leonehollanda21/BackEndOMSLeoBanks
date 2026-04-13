package com.leobanksoms.repository;

import com.leobanksoms.domain.model.Order;
import com.leobanksoms.domain.model.OrderStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repositório de alta performance para persistência de Ordens.
 *
 * DECISÃO DE ARQUITETURA: Usa NamedParameterJdbcTemplate em vez de JPA/Hibernate.
 * - Zero overhead de reflection e geração de queries em runtime.
 * - SQL explícito = total controle sobre índices e plano de execução.
 * - Essencial em sistemas de trading onde latência de escrita é crítica.
 */
@Repository
public class OrderRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public OrderRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ─────────────── SQL Constants ───────────────

    private static final String SQL_INSERT = """
            INSERT INTO orders (id, account_id, asset_id, quantity, unit_price, order_type, status, created_at, updated_at)
            VALUES (:id, :accountId, :assetId, :quantity, :unitPrice, :orderType, :status, :createdAt, :updatedAt)
            """;

    private static final String SQL_FIND_BY_ID = """
            SELECT id, account_id, asset_id, quantity, unit_price, total_amount,
                   order_type, status, created_at, updated_at
            FROM orders
            WHERE id = :id
            """;

    private static final String SQL_FIND_BY_ACCOUNT = """
            SELECT id, account_id, asset_id, quantity, unit_price, total_amount,
                   order_type, status, created_at, updated_at
            FROM orders
            WHERE account_id = :accountId
            ORDER BY created_at DESC
            LIMIT :limit OFFSET :offset
            """;

    private static final String SQL_UPDATE_STATUS = """
            UPDATE orders
            SET status = :status, updated_at = now()
            WHERE id = :id
            """;

    // ─────────────── Operações ───────────────

    /**
     * Persiste uma nova ordem no banco — caminho crítico de performance.
     *
     * @param order Ordem criada pelo serviço de domínio.
     * @return A própria ordem (com id já preenchido).
     */
    public Order save(Order order) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id",         order.getId())
                .addValue("accountId",  order.getAccountId())
                .addValue("assetId",    order.getAssetId())
                .addValue("quantity",   order.getQuantity())
                .addValue("unitPrice",  order.getUnitPrice())
                .addValue("orderType",  order.getOrderType().name())
                .addValue("status",     order.getStatus().name())
                .addValue("createdAt",  order.getCreatedAt())
                .addValue("updatedAt",  order.getUpdatedAt());

        jdbc.update(SQL_INSERT, params);
        return order;
    }

    /**
     * Busca uma ordre por ID.
     */
    public Optional<Order> findById(UUID id) {
        MapSqlParameterSource params = new MapSqlParameterSource("id", id);
        List<Order> results = jdbc.query(SQL_FIND_BY_ID, params, this::mapRow);
        return results.stream().findFirst();
    }

    /**
     * Lista ordens de uma conta com paginação.
     */
    public List<Order> findByAccountId(UUID accountId, int limit, int offset) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("accountId", accountId)
                .addValue("limit",     limit)
                .addValue("offset",    offset);
        return jdbc.query(SQL_FIND_BY_ACCOUNT, params, this::mapRow);
    }

    /**
     * Atualiza o status de uma ordem (usado pelo consumer do Ledger).
     */
    public void updateStatus(UUID orderId, OrderStatus newStatus) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id",     orderId)
                .addValue("status", newStatus.name());
        jdbc.update(SQL_UPDATE_STATUS, params);
    }

    // ─────────────── RowMapper ───────────────

    private Order mapRow(ResultSet rs, int rowNum) throws SQLException {
        Order order = new Order();
        order.setId(UUID.fromString(rs.getString("id")));
        order.setAccountId(UUID.fromString(rs.getString("account_id")));
        order.setAssetId(rs.getString("asset_id"));
        order.setQuantity(rs.getBigDecimal("quantity"));
        order.setUnitPrice(rs.getBigDecimal("unit_price"));
        order.setTotalAmount(rs.getBigDecimal("total_amount"));
        order.setOrderType(com.leobanksoms.domain.model.OrderType.valueOf(rs.getString("order_type")));
        order.setStatus(OrderStatus.valueOf(rs.getString("status")));
        order.setCreatedAt(rs.getObject("created_at", java.time.OffsetDateTime.class));
        order.setUpdatedAt(rs.getObject("updated_at", java.time.OffsetDateTime.class));
        return order;
    }
}
