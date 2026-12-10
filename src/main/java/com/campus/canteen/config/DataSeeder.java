package com.campus.canteen.config;

import com.campus.canteen.domain.*;
import com.campus.canteen.repo.*;
import com.campus.canteen.security.PasswordHasher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * Seeds demo data so the app is usable the moment it starts.
 *
 * <p>Pickup slots are daily recurring windows (breakfast, lunch, snacks, dinner). A booking
 * always targets the <em>next</em> occurrence of a slot, so the demo works at any time of day
 * instead of failing with "all slots closed" at 10 PM.</p>
 */
@Configuration
public class DataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    @Bean
    CommandLineRunner seed(CategoryRepository categories, MenuItemRepository menu, TimeSlotRepository slots,
                           UserRepository users) {
        return args -> {
            if (users.count() == 0) {
                users.save(user("Aarav Sharma", "student@campus.edu", "student123", Role.STUDENT, "1500.00"));
                users.save(user("Meera Iyer", "kitchen@campus.edu", "kitchen123", Role.STAFF, "0"));
                users.save(user("Rahul Verma", "admin@campus.edu", "admin123", Role.ADMIN, "0"));
                log.info("Seeded demo users: student@campus.edu / kitchen@campus.edu / admin@campus.edu");
            }

            if (categories.count() == 0) {
                Category meals = categories.save(new Category("Meals", 1));
                Category snacks = categories.save(new Category("Snacks", 2));
                Category drinks = categories.save(new Category("Beverages", 3));

                menu.save(item("Veg Thali", "Dal, rice, roti, sabzi", "70.00", true, 40, meals));
                menu.save(item("Chicken Biryani", "Hyderabadi style, served with raita", "130.00", false, 25, meals));
                menu.save(item("Masala Dosa", "Crisp dosa with potato filling", "55.00", true, 50, meals));
                menu.save(item("Paneer Wrap", "Whole wheat wrap with mint chutney", "80.00", true, 30, snacks));
                menu.save(item("Samosa", "Two pieces, hot from the fryer", "25.00", true, 80, snacks));
                menu.save(item("Cold Coffee", "Tall glass, extra thick", "45.00", true, 60, drinks));
                menu.save(item("Masala Chai", "Cardamom and ginger", "15.00", true, 120, drinks));
            }

            if (slots.count() == 0) {
                slots.save(new TimeSlot("Breakfast 08:30-10:30", LocalTime.of(8, 30), LocalTime.of(10, 30), 50));
                slots.save(new TimeSlot("Lunch 12:00-14:30", LocalTime.of(12, 0), LocalTime.of(14, 30), 120));
                slots.save(new TimeSlot("Snacks 16:00-18:00", LocalTime.of(16, 0), LocalTime.of(18, 0), 80));
                slots.save(new TimeSlot("Dinner 19:00-20:30", LocalTime.of(19, 0), LocalTime.of(20, 30), 60));
            }
        };
    }

    private static AppUser user(String name, String email, String password, Role role, String wallet) {
        AppUser u = new AppUser();
        u.setName(name);
        u.setEmail(email);
        u.setPasswordHash(PasswordHasher.hash(password));
        u.setRole(role);
        u.setWalletBalance(new BigDecimal(wallet));
        return u;
    }

    private static MenuItem item(String name, String description, String price, boolean veg,
                                 int stock, Category category) {
        MenuItem m = new MenuItem(name, description, new BigDecimal(price), veg, stock);
        m.setCategory(category);
        return m;
    }
}
