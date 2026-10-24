package com.campusfind.config;

import com.campusfind.entity.Item;
import com.campusfind.enums.ItemCategory;
import com.campusfind.enums.ItemStatus;
import com.campusfind.enums.ReportType;
import com.campusfind.service.ItemService;
import com.campusfind.service.StatusTransitionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Automatically seeds realistic college campus lost and found items into the database
 * on initial startup in dev profile when no items exist.
 */
@Component
@Profile("dev")
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final ItemService itemService;

    public DataSeeder(ItemService itemService) {
        this.itemService = itemService;
    }

    @Override
    public void run(String... args) {
        if (itemService.countTotalItems() > 0) {
            log.info("Database already contains items. Skipping seed data generation.");
            return;
        }

        log.info("Seeding initial campus lost and found records for demonstration...");

        // 1. Lost: Casio Scientific Calculator fx-991CW
        Item item1 = new Item(
                "Casio Scientific Calculator fx-991CW",
                ItemCategory.ELECTRONICS,
                "White casing scientific calculator left on the 3rd floor CSE lab bench.",
                "CSE Lab 3, 3rd Floor, Tech Block",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Ananya Sharma",
                LocalDateTime.now().minusDays(1).minusHours(2)
        );
        item1.setReporterEmail("asharma@college.edu");
        item1.setReporterPhone("9876543210");
        itemService.reportItem(item1, "Discovered missing after afternoon Data Structures lab");

        // 2. Lost: HP Laptop Charger 65W
        Item item2 = new Item(
                "HP 65W Blue-Pin Laptop Charger",
                ItemCategory.ELECTRONICS,
                "Original HP laptop adapter with standard 3-pin cable. Left near charging socket.",
                "Central Library, Digital Section Desk 14",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Rohit Sen",
                LocalDateTime.now().minusDays(2)
        );
        item2.setReporterEmail("rsen@college.edu");
        item2.setReporterPhone("9812345678");
        Item reported2 = itemService.reportItem(item2, "Left plugged in overnight");
        itemService.updateItemStatus(reported2.getId(), ItemStatus.POTENTIALLY_FOUND,
                "Librarian noted a similar adapter at front counter", "Library Staff");

        // 3. Lost & Returned: Student ID Card
        Item item3 = new Item(
                "Student ID Card - CSE Dept (Roll # 324103210046)",
                ItemCategory.IDENTITY_CARDS,
                "Official laminated college identity card with blue neck lanyard.",
                "Mechanical Workshop Block, Corridor",
                ReportType.LOST,
                ItemStatus.REPORTED_LOST,
                "Priya Reddy",
                LocalDateTime.now().minusDays(4)
        );
        item3.setReporterEmail("preddy@college.edu");
        Item reported3 = itemService.reportItem(item3, "Slipped out of pocket during morning shift");
        itemService.updateItemStatus(reported3.getId(), ItemStatus.POTENTIALLY_FOUND,
                "Found by workshop attendant", "Attendant Kotesh");
        itemService.updateItemStatus(reported3.getId(), ItemStatus.RETURNED,
                "Handed over to student after verification", "HOD Office");

        // 4. Found: Hostel Room Key Bundle
        Item item4 = new Item(
                "Hostel Room Key Bundle with Blue Spiral Ring",
                ItemCategory.KEYS,
                "Two Godrej keys attached to a blue flexible spiral ring with a metallic tag.",
                "College Cafeteria, Counter 2",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Cafeteria Staff Subba Rao",
                LocalDateTime.now().minusHours(5)
        );
        item4.setCustodyLocation("Security Gate 1 Main Booth");
        itemService.reportItem(item4, "Handed over by student sitting at table 8");

        // 5. Found & Claimed: Stainless Steel Water Bottle
        Item item5 = new Item(
                "Milton Thermosteel 750ml Bottle (Silver)",
                ItemCategory.OTHERS,
                "Silver insulated flask with subtle red stickers on the cap.",
                "College Sports Pavilion, Badminton Court B",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Coach D. Kumar",
                LocalDateTime.now().minusDays(1).minusHours(6)
        );
        item5.setCustodyLocation("Physical Education Department Desk");
        Item reported5 = itemService.reportItem(item5, "Left on spectator bench after evening match");
        itemService.updateItemStatus(reported5.getId(), ItemStatus.CLAIMED,
                "Student Rahul verified identifying stickers on bottle", "Coach D. Kumar");

        // 6. Found & Returned: Leather Wallet
        Item item6 = new Item(
                "Brown Leather Wallet with Bus Pass",
                ItemCategory.BAGS_WALLETS,
                "Mens brown bi-fold wallet containing college bus route 14 pass.",
                "Auditorium Foyer, Row G",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Admin Staff V. Prasad",
                LocalDateTime.now().minusDays(3)
        );
        item6.setCustodyLocation("Administrative Building, Room 102");
        Item reported6 = itemService.reportItem(item6, "Found during auditorium cleaning");
        itemService.updateItemStatus(reported6.getId(), ItemStatus.CLAIMED,
                "Owner matched bus pass photo", "Admin Officer");
        itemService.updateItemStatus(reported6.getId(), ItemStatus.RETURNED,
                "Collected by student with receipt acknowledgment", "Admin Officer");

        // 7. Found: Prescription Spectacles
        Item item7 = new Item(
                "Prescription Spectacles with Matte Black Frame",
                ItemCategory.CLOTHING_ACCESSORIES,
                "Rectangular rimless/matte black spectacles in a hard brown case.",
                "Seminar Hall 2, Desk Row 3",
                ReportType.FOUND,
                ItemStatus.REPORTED_FOUND,
                "Dr. S. K. Murthy",
                LocalDateTime.now().minusHours(18)
        );
        item7.setCustodyLocation("CSE Department Office, File Cabinet A");
        itemService.reportItem(item7, "Recovered after Guest Lecture session");

        log.info("Successfully seeded 7 realistic demonstration items across lost and found lifecycles.");
    }
}
