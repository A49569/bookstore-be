package com.example.bookstore.service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.bookstore.dto.CartDTO;
import com.example.bookstore.dto.CartDetailDTO;
import com.example.bookstore.model.Cart;
import com.example.bookstore.model.CartDetail;
import com.example.bookstore.model.Product;
import com.example.bookstore.model.User;
import com.example.bookstore.repository.CartDetailRepository;
import com.example.bookstore.repository.CartRepository;
import com.example.bookstore.repository.ProductRepository;
import com.example.bookstore.repository.UserRepository;

@Service
public class CartService {

    private final CartRepository cartRepository;
    private final CartDetailRepository cartDetailRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final ProductService productService;
    private final VipDiscountService vipDiscountService;

    public CartService(CartRepository cartRepository,
                       CartDetailRepository cartDetailRepository,
                       UserRepository userRepository,
                       ProductRepository productRepository,
                       ProductService productService,
                       VipDiscountService vipDiscountService) {
        this.cartRepository = cartRepository;
        this.cartDetailRepository = cartDetailRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.productService = productService;
        this.vipDiscountService = vipDiscountService;
    }

    // Chuyển đổi Cart thành CartDTO
    private CartDTO convertToDTO(Cart cart) {
        String role = cart.getUser().getRole();

        CartDTO dto = new CartDTO();
        dto.setCartId(cart.getCartId());
        dto.setUserId(cart.getUser().getUserId());

        List<CartDetailDTO> detailDTOs = cart.getCartDetails().stream()
            .map(detail -> convertToDTO(detail, role))
            .collect(Collectors.toList());
        dto.setCartDetails(detailDTOs);

        // Recalculate total using VIP-adjusted prices
        int total = detailDTOs.stream()
            .mapToInt(CartDetailDTO::getSubtotal)
            .sum();
        dto.setTotalAmount(total);

        return dto;
    }

    // Chuyển đổi CartDetail thành CartDetailDTO, applying VIP discount if applicable
    private CartDetailDTO convertToDTO(CartDetail detail, String userRole) {
        CartDetailDTO dto = new CartDetailDTO();
        dto.setCartDetailId(detail.getCartDetailId());
        dto.setCartId(detail.getCart().getCartId());
        dto.setProductId(detail.getProduct().getProductId());
        dto.setProductName(detail.getProduct().getName());

        int originalPrice    = detail.getProduct().getPrice();
        int productDiscount  = detail.getProduct().getDiscount();
        int productRealPrice = detail.getProduct().getRealPrice(); // after product's own discount

        dto.setOriginalPrice(originalPrice);
        dto.setDiscount(productDiscount);
        dto.setDiscountedPrice(productRealPrice);

        // Apply VIP discount on top of the already-discounted product price
        int vipDiscountPercent = vipDiscountService.getDiscountPercent(userRole);
        if (vipDiscountPercent > 0) {
            int vipPrice = vipDiscountService.applyDiscount(productRealPrice, userRole);
            dto.setVipPrice(vipPrice);
            dto.setVipDiscount(vipDiscountPercent);
        }

        dto.setQuantity(detail.getQuantity());

        String imageUrl = productService.getFirstProductImage(detail.getProduct().getProductId());
        dto.setProductImageUrl(imageUrl);

        return dto;
    }

    // Lấy giỏ hàng của người dùng
    public CartDTO getCartByUser(Long userId) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return null;
        }

        Cart cart = cartRepository.findByUser(user)
            .orElseGet(() -> {
                Cart newCart = new Cart();
                newCart.setUser(user);
                newCart.setCartDetails(new ArrayList<>());
                return cartRepository.save(newCart);
            });

        return convertToDTO(cart);
    }

    private CartDetail createNewCartDetail(Cart cart, Product product) {
        CartDetail newDetail = new CartDetail();
        newDetail.setCart(cart);
        newDetail.setProduct(product);
        newDetail.setQuantity(0);
        return newDetail;
    }

    // Thêm sản phẩm vào giỏ hàng
    @Transactional
    public CartDTO addToCart(Long userId, Long productId, int quantity) {
        if (quantity <= 0) {
            return null;
        }

        User user = userRepository.findById(userId).orElse(null);
        Product product = productRepository.findById(productId).orElse(null);
        if (user == null || product == null) {
            return null;
        }

        Cart cart = cartRepository.findByUser(user)
            .orElseGet(() -> {
                Cart newCart = new Cart();
                newCart.setUser(user);
                newCart.setCartDetails(new ArrayList<>());
                return cartRepository.save(newCart);
            });

        final Cart finalCart = cart;
        final Product finalProduct = product;
        CartDetail detail = cartDetailRepository.findByCartAndProduct(cart, product)
            .orElseGet(() -> createNewCartDetail(finalCart, finalProduct));

        detail.setQuantity(detail.getQuantity() + quantity);
        cartDetailRepository.save(detail);

        // Reload to get fresh cartDetails list
        cart = cartRepository.findById(cart.getCartId()).orElse(cart);
        cart = cartRepository.save(cart);

        return convertToDTO(cart);
    }

    // Cập nhật số lượng sản phẩm trong giỏ hàng
    @Transactional
    public CartDTO updateCartItemQuantity(Long userId, Long productId, int quantity) {
        if (quantity < 0) {
            return null;
        }

        User user = userRepository.findById(userId).orElse(null);
        Product product = productRepository.findById(productId).orElse(null);
        if (user == null || product == null) {
            return null;
        }

        Cart cart = cartRepository.findByUser(user).orElse(null);
        if (cart == null) {
            return null;
        }

        CartDetail detail = cartDetailRepository.findByCartAndProduct(cart, product).orElse(null);
        if (detail == null) {
            return null;
        }

        if (quantity == 0) {
            cartDetailRepository.delete(detail);
        } else {
            detail.setQuantity(quantity);
            cartDetailRepository.save(detail);
        }

        cart = cartRepository.findById(cart.getCartId()).orElse(cart);
        cart = cartRepository.save(cart);

        return convertToDTO(cart);
    }

    // Xóa sản phẩm khỏi giỏ hàng
    @Transactional
    public CartDTO removeFromCart(Long userId, Long productId) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return null;

        Cart cart = cartRepository.findByUser(user).orElse(null);
        if (cart == null) return null;

        Product product = productRepository.findById(productId).orElse(null);
        if (product == null) {
            List<CartDetail> detailsToRemove = cart.getCartDetails().stream()
                    .filter(d -> d.getProduct() != null &&
                            d.getProduct().getProductId().equals(productId))
                    .collect(Collectors.toList());

            for (CartDetail d : detailsToRemove) {
                cart.getCartDetails().remove(d);
                cartDetailRepository.delete(d);
            }
            cart = cartRepository.save(cart);
            return convertToDTO(cart);
        }

        CartDetail detail = cartDetailRepository.findByCartAndProduct(cart, product).orElse(null);
        if (detail == null) {
            return convertToDTO(cart);
        }

        cart.getCartDetails().remove(detail);
        cartDetailRepository.delete(detail);
        cart = cartRepository.save(cart);

        return convertToDTO(cart);
    }

    // Xóa toàn bộ giỏ hàng
    @Transactional
    public void clearCart(Long userId) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return;

        Cart cart = cartRepository.findByUser(user).orElse(null);
        if (cart != null) {
            cart.getCartDetails().clear();
            cart.setTotalAmount(0);
            cartRepository.save(cart);
        }
    }
}
