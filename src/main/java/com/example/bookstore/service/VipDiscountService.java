package com.example.bookstore.service;

import org.springframework.stereotype.Service;

/**
 * Central source of truth for VIP discount percentages and tier thresholds.
 *
 * Tiers (based on cumulative DELIVERED order spend):
 *   VIP1 → ≥ 1,000,000 đ  → 10% off
 *   VIP2 → ≥ 5,000,000 đ  → 20% off
 *   VIP3 → ≥ 10,000,000 đ → 35% off
 */
@Service
public class VipDiscountService {

    public static final long VIP1_THRESHOLD = 1_000_000L;
    public static final long VIP2_THRESHOLD = 5_000_000L;
    public static final long VIP3_THRESHOLD = 10_000_000L;

    // ── Discount lookup ───────────────────────────────────────

    /** Returns the VIP discount percentage for a role string (0 for non-VIP). */
    public int getDiscountPercent(String role) {
        if (role == null) return 0;
        return switch (role.toUpperCase()) {
            case "VIP1" -> 10;
            case "VIP2" -> 20;
            case "VIP3" -> 35;
            default     -> 0;
        };
    }

    /**
     * Applies the VIP discount to a base price and returns the final price.
     * e.g. applyDiscount(100_000, "VIP2") → 80_000
     */
    public int applyDiscount(int basePrice, String role) {
        int percent = getDiscountPercent(role);
        if (percent == 0) return basePrice;
        return (int) Math.round(basePrice * (100 - percent) / 100.0);
    }

    public boolean isVip(String role) {
        return getDiscountPercent(role) > 0;
    }

    // ── Auto-upgrade logic ────────────────────────────────────

    /**
     * Determines what VIP role a user should have based on their
     * total delivered spend. Never downgrades — returns the higher of
     * the earned tier and the current role.
     *
     * @param totalDeliveredSpend sum of totalAmount for all DELIVERED orders
     * @param currentRole         the user's existing role string
     * @return the role string to set (unchanged if no upgrade needed)
     */
    public String computeEarnedRole(long totalDeliveredSpend, String currentRole) {
        String earned;
        if (totalDeliveredSpend >= VIP3_THRESHOLD) {
            earned = "VIP3";
        } else if (totalDeliveredSpend >= VIP2_THRESHOLD) {
            earned = "VIP2";
        } else if (totalDeliveredSpend >= VIP1_THRESHOLD) {
            earned = "VIP1";
        } else {
            earned = currentRole; // below any threshold → no change
        }
        return higherTier(earned, currentRole);
    }

    /** Returns true when the earned role is a promotion over the current one. */
    public boolean isUpgrade(String earnedRole, String currentRole) {
        return tierRank(earnedRole) > tierRank(currentRole);
    }

    // ── Progress helpers (for the frontend progress bar) ─────

    /** Returns the spend threshold needed to reach the next tier after currentRole. */
    public long nextThreshold(String currentRole) {
        return switch (currentRole == null ? "" : currentRole.toUpperCase()) {
            case "VIP3" -> VIP3_THRESHOLD; // already at max
            case "VIP2" -> VIP3_THRESHOLD;
            case "VIP1" -> VIP2_THRESHOLD;
            default     -> VIP1_THRESHOLD;
        };
    }

    /** Returns the spend threshold of the current tier (lower bound), 0 for non-VIP. */
    public long currentThreshold(String currentRole) {
        return switch (currentRole == null ? "" : currentRole.toUpperCase()) {
            case "VIP3" -> VIP3_THRESHOLD;
            case "VIP2" -> VIP2_THRESHOLD;
            case "VIP1" -> VIP1_THRESHOLD;
            default     -> 0L;
        };
    }

    // ── Private helpers ───────────────────────────────────────

    private int tierRank(String role) {
        if (role == null) return 0;
        return switch (role.toUpperCase()) {
            case "VIP3" -> 4;
            case "VIP2" -> 3;
            case "VIP1" -> 2;
            case "USER" -> 1;
            default     -> 0; // staff roles — never auto-upgraded
        };
    }

    private String higherTier(String a, String b) {
        return tierRank(a) >= tierRank(b) ? a : b;
    }
}
