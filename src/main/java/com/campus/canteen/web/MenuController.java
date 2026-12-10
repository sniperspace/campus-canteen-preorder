package com.campus.canteen.web;

import com.campus.canteen.domain.MenuItem;
import com.campus.canteen.repo.MenuItemRepository;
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

    public MenuController(MenuService menu) {
        this.menu = menu;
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
