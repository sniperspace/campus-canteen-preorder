package com.campus.canteen.jdbc;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

/**
 * Plain JDBC data access for the menu module, written with explicit SQL through
 * Spring's JdbcTemplate (a thin wrapper over java.sql.PreparedStatement).
 *
 * <p>This class exists alongside the JPA repositories on purpose: it demonstrates the
 * JDBC / raw-SQL insert, update, delete and search operations required by the project
 * specification, and it runs unchanged on H2 and on MySQL.</p>
 */
@Repository
public class MenuJdbcDao {

    /** A flat row, deliberately not a JPA entity. */
    public record MenuRow(Long id, String name, String description, BigDecimal price,
                          boolean veg, boolean available, int stockCount, Long categoryId) {}

    private static final String SELECT_COLUMNS =
            "select id, name, description, price, veg, available, stock_count, category_id from menu_item ";

    private static final RowMapper<MenuRow> MAPPER = (rs, rowNum) -> new MenuRow(
            rs.getLong("id"),
            rs.getString("name"),
            rs.getString("description"),
            rs.getBigDecimal("price"),
            rs.getBoolean("veg"),
            rs.getBoolean("available"),
            rs.getInt("stock_count"),
            rs.getLong("category_id"));

    private final JdbcTemplate jdbc;

    public MenuJdbcDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------- SEARCH ----------------

    /** Case-insensitive text search over name and description. */
    public List<MenuRow> search(String term, int limit) {
        String like = "%" + (term == null ? "" : term.trim()) + "%";
        return jdbc.query(SELECT_COLUMNS +
                        "where lower(name) like lower(?) or lower(description) like lower(?) " +
                        "order by name limit ?",
                MAPPER, like, like, limit);
    }

    public List<MenuRow> findByCategory(Long categoryId) {
        return jdbc.query(SELECT_COLUMNS + "where category_id = ? order by name", MAPPER, categoryId);
    }

    public MenuRow findById(Long id) {
        List<MenuRow> rows = jdbc.query(SELECT_COLUMNS + "where id = ?", MAPPER, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    // ---------------- INSERT / UPDATE / DELETE ----------------

    /** INSERT ... RETURNING is not portable, so the generated key is read back from the statement. */
    public Long insert(String name, String description, BigDecimal price, boolean veg,
                       int stockCount, Long categoryId) {
        var keyHolder = new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbc.update(connection -> {
            var ps = connection.prepareStatement(
                    "insert into menu_item (name, description, price, veg, available, stock_count, category_id, prep_minutes, version) " +
                    "values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    java.sql.Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, name);
            ps.setString(2, description);
            ps.setBigDecimal(3, price);
            ps.setBoolean(4, veg);
            ps.setBoolean(5, true);
            ps.setInt(6, stockCount);
            ps.setLong(7, categoryId);
            ps.setInt(8, 5);
            ps.setLong(9, 0L);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? null : key.longValue();
    }

    public int updatePriceAndStock(Long id, BigDecimal price, int stockCount) {
        return jdbc.update("update menu_item set price = ?, stock_count = ? where id = ?",
                price, stockCount, id);
    }

    public int setAvailability(Long id, boolean available) {
        return jdbc.update("update menu_item set available = ? where id = ?", available, id);
    }

    /** Soft delete: order history still points at the row. */
    public int delete(Long id) {
        return jdbc.update("update menu_item set available = false where id = ?", id);
    }

    public int countAll() {
        Integer n = jdbc.queryForObject("select count(*) from menu_item", Integer.class);
        return n == null ? 0 : n;
    }
}
