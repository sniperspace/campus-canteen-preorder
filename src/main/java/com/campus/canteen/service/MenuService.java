package com.campus.canteen.service;

import com.campus.canteen.domain.Category;
import com.campus.canteen.domain.MenuItem;
import com.campus.canteen.domain.TimeSlot;
import com.campus.canteen.repo.CategoryRepository;
import com.campus.canteen.repo.MenuItemRepository;
import com.campus.canteen.repo.TimeSlotRepository;
import com.campus.canteen.security.ApiException;
import com.campus.canteen.web.Dtos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class MenuService {

    private final MenuItemRepository menu;
    private final CategoryRepository categories;
    private final TimeSlotRepository slots;
    private final long cutoffMinutes;

    public MenuService(MenuItemRepository menu, CategoryRepository categories, TimeSlotRepository slots,
                       @org.springframework.beans.factory.annotation.Value("${app.slot.cutoff-minutes:10}") long cutoffMinutes) {
        this.menu = menu;
        this.categories = categories;
        this.slots = slots;
        this.cutoffMinutes = cutoffMinutes;
    }

    public List<Dtos.MenuItemView> listMenu(boolean onlyAvailable, Long categoryId, Boolean veg) {
        return menu.findAll().stream()
                .filter(m -> !onlyAvailable || m.isAvailable())
                .filter(m -> categoryId == null || m.getCategory().getId().equals(categoryId))
                .filter(m -> veg == null || m.isVeg() == veg)
                .sorted(java.util.Comparator
                        .comparingInt((MenuItem m) -> m.getCategory().getDisplayOrder())
                        .thenComparing(MenuItem::getName))
                .map(Dtos.MenuItemView::of)
                .toList();
    }

    public List<Dtos.CategoryView> listCategories() {
        return categories.findAllByOrderByDisplayOrderAsc().stream().map(Dtos.CategoryView::of).toList();
    }

    public List<Dtos.SlotView> listSlots() {
        LocalDateTime now = LocalDateTime.now();
        return slots.findAllByOrderByStartTimeAsc().stream()
                .map(s -> Dtos.SlotView.of(s, isOpen(s, now)))
                .toList();
    }

    private boolean isOpen(TimeSlot s, LocalDateTime now) {
        return com.campus.canteen.service.SlotClock.isBookable(s, cutoffMinutes);
    }

    @Transactional
    public Dtos.MenuItemView upsert(Long id, Dtos.MenuItemUpsert req) {
        MenuItem item = id == null ? new MenuItem() : menu.findById(id)
                .orElseThrow(() -> new ApiException(404, "ITEM_NOT_FOUND", "Menu item not found"));
        Category category = categories.findById(req.categoryId())
                .orElseThrow(() -> new ApiException(404, "CATEGORY_NOT_FOUND", "Category not found"));
        item.setName(req.name().trim());
        item.setDescription(req.description());
        item.setPrice(req.price());
        item.setCategory(category);
        item.setVeg(req.veg());
        item.setAvailable(req.available());
        item.setStockCount(req.stockCount());
        item.setPrepMinutes(req.prepMinutes());
        return Dtos.MenuItemView.of(menu.save(item));
    }

    @Transactional
    public Dtos.MenuItemView updateStock(Long id, Dtos.StockUpdate req) {
        MenuItem item = menu.findById(id)
                .orElseThrow(() -> new ApiException(404, "ITEM_NOT_FOUND", "Menu item not found"));
        if (req.stockCount() != null) item.setStockCount(req.stockCount());
        if (req.available() != null) item.setAvailable(req.available());
        return Dtos.MenuItemView.of(menu.save(item));
    }

    @Transactional
    public void delete(Long id) {
        MenuItem item = menu.findById(id)
                .orElseThrow(() -> new ApiException(404, "ITEM_NOT_FOUND", "Menu item not found"));
        item.setAvailable(false); // soft delete: old orders still reference the id
        menu.save(item);
    }
}
