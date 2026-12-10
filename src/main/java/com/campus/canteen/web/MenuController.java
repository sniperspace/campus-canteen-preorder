package com.campus.canteen.web;

import com.campus.canteen.jdbc.MenuJdbcDao;
import com.campus.canteen.security.ApiException;
import com.campus.canteen.security.AuthContext;
import com.campus.canteen.service.MenuService;
import com.campus.canteen.web.Dtos.MenuItemUpsert;
import com.campus.canteen.web.Dtos.StockUpdate;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class MenuController {

    private final MenuService menu;
    private final MenuJdbcDao menuJdbc;

    public MenuController(MenuService menu, MenuJdbcDao menuJdbc) {
        this.menu = menu;
        this.menuJdbc = menuJdbc;
    }

    /**
     * SQL search (requirement: Search operation) implemented with plain JDBC,
     * not with the ORM, so the query is visible as SQL.
     */
    @GetMapping("/menu/search")
    public java.util.List<MenuJdbcDao.MenuRow> search(@RequestParam(name = "q", defaultValue = "") String q,
                                                     @RequestParam(name = "limit", defaultValue = "20") int limit) {
        return menuJdbc.search(q, Math.max(1, Math.min(50, limit)));
    }

    /** Public: the menu is readable before login so the landing page can show it. */
    @GetMapping("/menu")
    public List<Dtos.MenuItemView> menu(@RequestParam(defaultValue = "false") boolean onlyAvailable,
                                        @RequestParam(required = false) Long categoryId,
                                        @RequestParam(required = false) Boolean veg) {
        return menu.listMenu(onlyAvailable, categoryId, veg);
    }

    @GetMapping("/categories")
    public List<Dtos.CategoryView> categories() {
        return menu.listCategories();
    }

    @GetMapping("/slots")
    public List<Dtos.SlotView> slots() {
        return menu.listSlots();
    }

    // ---------------- admin ----------------

    @PostMapping("/admin/menu")
    public Dtos.MenuItemView create(@Valid @RequestBody MenuItemUpsert req) {
        requireAdmin();
        return menu.upsert(null, req);
    }

    @PutMapping("/admin/menu/{id}")
    public Dtos.MenuItemView update(@PathVariable Long id, @Valid @RequestBody MenuItemUpsert req) {
        requireAdmin();
        return menu.upsert(id, req);
    }

    @PatchMapping("/admin/menu/{id}/stock")
    public Dtos.MenuItemView stock(@PathVariable Long id, @Valid @RequestBody StockUpdate req) {
        requireAdmin();
        return menu.updateStock(id, req);
    }

    @DeleteMapping("/admin/menu/{id}")
    public void disable(@PathVariable Long id) {
        requireAdmin();
        menu.delete(id);
    }

    private void requireAdmin() {
        AuthContext.requireRole("ADMIN", "STAFF");
    }
}
