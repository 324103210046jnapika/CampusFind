package com.campusfind.enums;

/**
 * Categorization of personal belongings commonly lost or found on campus.
 */
public enum ItemCategory {
    ELECTRONICS("Electronics & Gadgets"),
    IDENTITY_CARDS("ID Cards & Access Badges"),
    BOOKS_STATIONERY("Books & Stationery"),
    BAGS_WALLETS("Bags & Wallets"),
    KEYS("Keys"),
    CLOTHING_ACCESSORIES("Clothing & Personal Accessories"),
    OTHERS("Other Miscellaneous");

    private final String displayName;

    ItemCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
