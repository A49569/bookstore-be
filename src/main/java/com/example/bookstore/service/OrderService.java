package com.example.bookstore.service;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.bookstore.dto.OrderDTO;
import com.example.bookstore.dto.OrderDetailDTO;
import com.example.bookstore.model.Order;
import com.example.bookstore.model.OrderDetail;
import com.example.bookstore.model.Product;
import com.example.bookstore.model.User;
import com.example.bookstore.repository.OrderDetailRepository;
import com.example.bookstore.repository.OrderRepository;
import com.example.bookstore.repository.ProductRepository;
import com.example.bookstore.repository.UserRepository;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderDetailRepository orderDetailRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final ProductService productService;
    private final VipDiscountService vipDiscountService;

    public OrderService(OrderRepository orderRepository,
                       OrderDetailRepository orderDetailRepository,
                       UserRepository userRepository,
                       ProductRepository productRepository,
                       ProductService productService,
                       VipDiscountService vipDiscountService) {
        this.orderRepository = orderRepository;
        this.orderDetailRepository = orderDetailRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.productService = productService;
        this.vipDiscountService = vipDiscountService;
    }

    // Chuyển đổi Order thành OrderDTO
    private OrderDTO convertToDTO(Order order) {
        OrderDTO dto = new OrderDTO();
        dto.setOrderId(order.getOrderId());
        dto.setUserId(order.getUser().getUserId());
        dto.setOrderDate(order.getOrderDate());
        dto.setTotalAmount(order.getTotalAmount());
        dto.setStatus(order.getStatus());

        dto.setUseUserAddress(order.isUseUserAddress());
        dto.setShippingName(order.getShippingFullName());
        dto.setShippingPhone(order.getShippingPhone());
        dto.setShippingAddress(order.getShippingAddress());

        List<OrderDetailDTO> detailDTOs = order.getOrderDetails().stream()
            .map(this::convertToDTO)
            .collect(Collectors.toList());
        dto.setOrderDetails(detailDTOs);

        return dto;
    }

    // Chuyển đổi OrderDetail thành OrderDetailDTO
    private OrderDetailDTO convertToDTO(OrderDetail detail) {
        OrderDetailDTO dto = new OrderDetailDTO();
        dto.setOrderDetailId(detail.getOrderDetailId());
        dto.setOrderId(detail.getOrder().getOrderId());
        dto.setProductId(detail.getProduct().getProductId());
        dto.setProductName(detail.getProduct().getName());
        dto.setQuantity(detail.getQuantity());

        dto.setOriginalPrice(detail.getProduct().getPrice());
        dto.setDiscount(detail.getProduct().getDiscount());
        dto.setDiscountedPrice(detail.getProduct().getRealPrice());

        String imageUrl = productService.getFirstProductImage(detail.getProduct().getProductId());
        dto.setProductImageUrl(imageUrl);

        return dto;
    }

    // Lấy tất cả đơn hàng của một người dùng
    public Page<OrderDTO> getOrdersByUser(Long userId, Pageable pageable) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return Page.empty();
        }
        return orderRepository.findByUserOrderByOrderDateDesc(user, pageable)
                .map(this::convertToDTO);
    }

    // Lấy chi tiết một đơn hàng
    public OrderDTO getOrderById(Long orderId) {
        return orderRepository.findById(orderId)
                .map(this::convertToDTO)
                .orElse(null);
    }

    // Tạo đơn hàng mới
    @Transactional
    public OrderDTO createOrder(Long userId, List<OrderDetailDTO> items,
            boolean useUserAddress, String shippingName, String shippingPhone, String shippingAddress) {
        User user = userRepository.findById(userId).orElse(null);
        if (user == null || items.isEmpty()) {
            return null;
        }

        Order order = new Order();
        order.setUser(user);
        order.setOrderDate(new Date());
        order.setStatus("PENDING");
        order.setOrderDetails(new ArrayList<>());

        if (useUserAddress) {
            order.setShippingFullName(user.getFullName());
            order.setShippingPhone(user.getPhoneNumber());
            order.setShippingAddress(user.getAddress());
        } else {
            order.setShippingFullName(shippingName);
            order.setShippingPhone(shippingPhone);
            order.setShippingAddress(shippingAddress);
        }
        order.setUseUserAddress(useUserAddress);

        order = orderRepository.save(order);

        List<OrderDetail> details = new ArrayList<>();
        int totalAmount = 0;

        for (OrderDetailDTO item : items) {
            Product product = productRepository.findById(item.getProductId()).orElse(null);
            if (product == null || item.getQuantity() <= 0) {
                continue;
            }

            if (product.getStockQuantity() < item.getQuantity()) {
                throw new RuntimeException("Sản phẩm " + product.getName() + " không đủ số lượng trong kho");
            }

            OrderDetail detail = new OrderDetail();
            detail.setOrder(order);
            detail.setProduct(product);
            detail.setQuantity(item.getQuantity());

            // Apply VIP discount on top of the product's own discount
            int effectivePrice = vipDiscountService.applyDiscount(product.getRealPrice(), user.getRole());
            detail.setPrice(effectivePrice);

            details.add(detail);
            totalAmount += detail.getPrice() * detail.getQuantity();

            product.setSoldCount(product.getSoldCount() + item.getQuantity());
            product.setStockQuantity(product.getStockQuantity() - item.getQuantity());
            productRepository.save(product);
        }

        details = orderDetailRepository.saveAll(details);
        order.setOrderDetails(details);
        order.setTotalAmount(totalAmount);
        order = orderRepository.save(order);

        return convertToDTO(order);
    }

    // Cập nhật trạng thái đơn hàng
    @Transactional
    public OrderDTO updateOrderStatus(Long orderId, String status) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null) {
            return null;
        }

        String oldStatus = order.getStatus();
        order.setStatus(status);
        order = orderRepository.save(order);

        // Nếu đơn hàng bị hủy, cập nhật lại soldCount
        if (status.equals("CANCELLED") && !oldStatus.equals("CANCELLED")) {
            List<OrderDetail> details = orderDetailRepository.findByOrderOrderId(orderId);
            for (OrderDetail detail : details) {
                Product product = detail.getProduct();
                product.setSoldCount(Math.max(0, product.getSoldCount() - detail.getQuantity()));
                productRepository.save(product);
            }
        }

        // Khi đơn hàng được giao, kiểm tra nâng hạng VIP
        if ((status.equals("DELIVERED") || status.equals("PAID") || status.equals("CONFIRMED") || status.equals("EXPORTED")) && !oldStatus.equals(status)) {
            checkAndUpgradeVip(order.getUser());
        }

        return convertToDTO(order);
    }

    /**
     * Tính tổng chi tiêu các đơn DELIVERED và nâng hạng VIP nếu đủ điều kiện.
     * Không tác động đến tài khoản nhân viên.
     */
    private void checkAndUpgradeVip(User user) {
        String currentRole = user.getRole();

        // Không tự động thay đổi role của nhân viên
        if (currentRole != null) {
            switch (currentRole.toUpperCase()) {
                case "ADMIN", "IT", "SALES", "WAREHOUSE", "ACCOUNTANT" -> { return; }
            }
        }

        long totalSpend = orderRepository.sumCommittedTotalByUser(user);
        String newRole = vipDiscountService.computeEarnedRole(totalSpend, currentRole);

        if (vipDiscountService.isUpgrade(newRole, currentRole)) {
            user.setRole(newRole);
            userRepository.save(user);
            System.out.println("User " + user.getUsername() +
                " upgraded to " + newRole +
                " (total spend: " + totalSpend + ")");
        }
    }

    // Hủy đơn hàng
    @Transactional
    public boolean cancelOrder(Long orderId) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null || !order.getStatus().equals("PENDING")) {
            return false;
        }

        order.setStatus("CANCELLED");
        orderRepository.save(order);

        List<OrderDetail> details = orderDetailRepository.findByOrderOrderId(orderId);
        for (OrderDetail detail : details) {
            Product product = detail.getProduct();
            product.setSoldCount(Math.max(0, product.getSoldCount() - detail.getQuantity()));
            product.setStockQuantity(product.getStockQuantity() + detail.getQuantity());
            productRepository.save(product);
        }

        return true;
    }

    // Lấy danh sách đơn hàng theo trạng thái
    public Page<OrderDTO> getOrdersByStatus(String status, Pageable pageable) {
        return orderRepository.findByStatus(status, pageable)
                .map(this::convertToDTO);
    }

    // Lấy tất cả đơn hàng cho quản trị viên
    public Page<OrderDTO> getAllOrders(Pageable pageable) {
        return orderRepository.findAll(pageable)
                .map(this::convertToDTO);
    }

    // Lấy entity Order
    public Order getOrderEntity(Long orderId) {
        return orderRepository.findById(orderId).orElse(null);
    }
}
