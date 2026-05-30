package com.example.bookstore.dto;

public class CartDetailDTO {
    private Long cartDetailId;
    private Long cartId;
    private Long productId;
    private String productName;
    private int originalPrice;    // base price before any discount
    private int discountedPrice;  // price after product's own discount
    private int discount;         // product discount %
    private int vipPrice;         // price after VIP discount applied on top of discountedPrice
    private int vipDiscount;      // VIP discount % (0 if user is not VIP)
    private int quantity;
    private int subtotal;         // uses vipPrice if > 0, otherwise discountedPrice
    private String productImageUrl;

    public CartDetailDTO() {}

    // --- originalPrice ---
    public int getOriginalPrice() { return originalPrice; }
    public void setOriginalPrice(int originalPrice) { this.originalPrice = originalPrice; }

    // --- discountedPrice ---
    public int getDiscountedPrice() { return discountedPrice; }
    public void setDiscountedPrice(int discountedPrice) {
        this.discountedPrice = discountedPrice;
        recalcSubtotal();
    }

    // --- discount ---
    public int getDiscount() { return discount; }
    public void setDiscount(int discount) { this.discount = discount; }

    // --- vipPrice ---
    public int getVipPrice() { return vipPrice; }
    public void setVipPrice(int vipPrice) {
        this.vipPrice = vipPrice;
        recalcSubtotal();
    }

    // --- vipDiscount ---
    public int getVipDiscount() { return vipDiscount; }
    public void setVipDiscount(int vipDiscount) { this.vipDiscount = vipDiscount; }

    // --- productImageUrl ---
    public String getProductImageUrl() { return productImageUrl; }
    public void setProductImageUrl(String productImageUrl) { this.productImageUrl = productImageUrl; }

    // --- cartDetailId ---
    public Long getCartDetailId() { return cartDetailId; }
    public void setCartDetailId(Long cartDetailId) { this.cartDetailId = cartDetailId; }

    // --- cartId ---
    public Long getCartId() { return cartId; }
    public void setCartId(Long cartId) { this.cartId = cartId; }

    // --- productId ---
    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }

    // --- productName ---
    public String getProductName() { return productName; }
    public void setProductName(String productName) { this.productName = productName; }

    /** Backwards-compat: returns vipPrice when set, otherwise discountedPrice. */
    public int getPrice() { return vipPrice > 0 ? vipPrice : discountedPrice; }
    public void setPrice(int price) {
        this.discountedPrice = price;
        recalcSubtotal();
    }

    // --- quantity ---
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) {
        this.quantity = quantity;
        recalcSubtotal();
    }

    // --- subtotal ---
    public int getSubtotal() { return subtotal; }
    public void setSubtotal(int subtotal) { this.subtotal = subtotal; }

    private void recalcSubtotal() {
        int effectivePrice = vipPrice > 0 ? vipPrice : discountedPrice;
        this.subtotal = effectivePrice * this.quantity;
    }
}
