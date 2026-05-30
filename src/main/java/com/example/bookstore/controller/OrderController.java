package com.example.bookstore.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.bookstore.dto.ApiResponse;
import com.example.bookstore.dto.CreateOrderRequest;
import com.example.bookstore.dto.OrderDTO;
import com.example.bookstore.security.UserDetailsImpl;
import com.example.bookstore.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    // API lấy danh sách đơn hàng của người dùng hiện tại
    @GetMapping("/my-orders")
    public ResponseEntity<ApiResponse> getMyOrders(
            Authentication authentication,
            @PageableDefault(size = 10, page = 0) Pageable pageable) {
        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
        Page<OrderDTO> orders = orderService.getOrdersByUser(userDetails.getUser().getUserId(), pageable);
        return ResponseEntity.ok(new ApiResponse(true, "Lấy danh sách đơn hàng thành công", orders));
    }

    // API lấy chi tiết một đơn hàng
    @GetMapping("/{orderId}")
    public ResponseEntity<ApiResponse> getOrderById(
            @PathVariable Long orderId,
            Authentication authentication) {
        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
        OrderDTO order = orderService.getOrderById(orderId);
        
        if (order == null) {
            return ResponseEntity.notFound()
                .build();
        }

        // Kiểm tra xem người dùng có quyền xem đơn hàng này không
        if (!order.getUserId().equals(userDetails.getUser().getUserId()) && 
            !hasAdminOrStaffRole(userDetails)) {
            return ResponseEntity.status(403)
                .body(new ApiResponse(false, "Không có quyền xem đơn hàng này"));
        }

        return ResponseEntity.ok(new ApiResponse(true, "Lấy thông tin đơn hàng thành công", order));
    }

    // API tạo đơn hàng mới
    @PostMapping
    public ResponseEntity<ApiResponse> createOrder(
            Authentication authentication,
            @RequestBody CreateOrderRequest request) {
        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
        OrderDTO createdOrder = orderService.createOrder(
            userDetails.getUser().getUserId(), 
            request.getOrderDetails(),
            request.isUseUserAddress(),
            request.getShippingName(),
            request.getShippingPhone(),
            request.getShippingAddress()
        );
        
        if (createdOrder == null) {
            return ResponseEntity.badRequest()
                .body(new ApiResponse(false, "Tạo đơn hàng thất bại"));
        }
        
        return ResponseEntity.ok(new ApiResponse(true, "Tạo đơn hàng thành công", createdOrder));
    }

    // API cập nhật trạng thái đơn hàng
    @PutMapping("/{orderId}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'IT', 'SALES', 'WAREHOUSE')")
    public ResponseEntity<ApiResponse> updateOrderStatus(
            @PathVariable Long orderId,
            @RequestParam String status) {
        OrderDTO updatedOrder = orderService.updateOrderStatus(orderId, status);
        
        if (updatedOrder == null) {
            return ResponseEntity.notFound()
                .build();
        }
        
        return ResponseEntity.ok(new ApiResponse(true, "Cập nhật trạng thái đơn hàng thành công", updatedOrder));
    }

    // API hủy đơn hàng
    @PutMapping("/{orderId}/cancel")
    public ResponseEntity<ApiResponse> cancelOrder(
            @PathVariable Long orderId,
            Authentication authentication) {
        UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();
        OrderDTO order = orderService.getOrderById(orderId);
        
        if (order == null) {
            return ResponseEntity.notFound()
                .build();
        }

        // Kiểm tra xem người dùng có quyền hủy đơn hàng này không
        if (!order.getUserId().equals(userDetails.getUser().getUserId()) && 
            !hasAdminOrStaffRole(userDetails)) {
            return ResponseEntity.status(403)
                .body(new ApiResponse(false, "Không có quyền hủy đơn hàng này"));
        }

        boolean cancelled = orderService.cancelOrder(orderId);
        if (!cancelled) {
            return ResponseEntity.badRequest()
                .body(new ApiResponse(false, "Không thể hủy đơn hàng này"));
        }
        
        return ResponseEntity.ok(new ApiResponse(true, "Hủy đơn hàng thành công"));
    }

    // API xác nhận đơn hàng (nhân viên xác nhận sau khi khách hàng đặt)
    @PutMapping("/{orderId}/confirm")
    @PreAuthorize("hasAnyRole('ADMIN', 'IT', 'SALES')")
    public ResponseEntity<ApiResponse> confirmOrder(
            @PathVariable Long orderId) {
        OrderDTO order = orderService.getOrderById(orderId);

        if (order == null) {
            return ResponseEntity.notFound().build();
        }

        if (!order.getStatus().equals("PENDING") && !order.getStatus().equals("PAID")) {
            return ResponseEntity.badRequest()
                .body(new ApiResponse(false, "Chỉ có thể xác nhận đơn hàng ở trạng thái Chờ xử lý hoặc Đã thanh toán"));
        }

        OrderDTO confirmed = orderService.updateOrderStatus(orderId, "CONFIRMED");
        return ResponseEntity.ok(new ApiResponse(true, "Xác nhận đơn hàng thành công", confirmed));
    }

    // API lấy danh sách đơn hàng theo trạng thái
    @GetMapping("/by-status")
    @PreAuthorize("hasAnyRole('ADMIN', 'IT', 'SALES', 'WAREHOUSE')")
    public ResponseEntity<ApiResponse> getOrdersByStatus(
            @RequestParam String status,
            @PageableDefault(size = 10, page = 0) Pageable pageable) {
        Page<OrderDTO> orders = orderService.getOrdersByStatus(status, pageable);
        return ResponseEntity.ok(new ApiResponse(true, "Lấy danh sách đơn hàng theo trạng thái thành công", orders));
    }

    // API lấy tất cả đơn hàng cho quản trị viên và nhân viên kho
    @GetMapping("/admin/all")
    @PreAuthorize("hasAnyRole('ADMIN', 'IT', 'SALES', 'WAREHOUSE')")
    @Operation(summary = "Lấy tất cả đơn hàng cho quản trị viên và nhân viên kho")
    public ResponseEntity<ApiResponse> getAllOrders(
            @PageableDefault(size = 10, page = 0) Pageable pageable) {
        Page<OrderDTO> orders = orderService.getAllOrders(pageable);
        return ResponseEntity.ok(new ApiResponse(true, "Lấy danh sách đơn hàng thành công", orders));
    }

    // API xuất kho - nhân viên kho xử lý đơn hàng đã xác nhận
    @PutMapping("/{orderId}/export")
    @PreAuthorize("hasAnyRole('ADMIN', 'IT', 'WAREHOUSE')")
    @Operation(summary = "Nhân viên kho xuất hàng cho đơn hàng đã xác nhận")
    public ResponseEntity<ApiResponse> exportOrder(
            @PathVariable Long orderId) {
        OrderDTO order = orderService.getOrderById(orderId);

        if (order == null) {
            return ResponseEntity.notFound().build();
        }

        if (!order.getStatus().equals("CONFIRMED")) {
            return ResponseEntity.badRequest()
                .body(new ApiResponse(false, "Chỉ có thể xuất kho cho đơn hàng đã được xác nhận"));
        }

        OrderDTO exported = orderService.updateOrderStatus(orderId, "EXPORTED");
        return ResponseEntity.ok(new ApiResponse(true, "Xuất kho thành công", exported));
    }

    // API lấy danh sách đơn hàng đã xác nhận (cho nhân viên kho)
    @GetMapping("/warehouse/confirmed")
    @PreAuthorize("hasAnyRole('ADMIN', 'IT', 'WAREHOUSE')")
    @Operation(summary = "Lấy danh sách đơn hàng đã xác nhận chờ xuất kho")
    public ResponseEntity<ApiResponse> getConfirmedOrders(
            @PageableDefault(size = 10, page = 0) Pageable pageable) {
        Page<OrderDTO> orders = orderService.getOrdersByStatus("CONFIRMED", pageable);
        return ResponseEntity.ok(new ApiResponse(true, "Lấy danh sách đơn hàng chờ xuất kho thành công", orders));
    }

    // Helper: kiểm tra xem người dùng có vai trò staff không (ADMIN, IT, SALES)
    private boolean hasAdminOrStaffRole(UserDetailsImpl userDetails) {
        return userDetails.getAuthorities().stream().anyMatch(a ->
            a.getAuthority().equals("ROLE_ADMIN") ||
            a.getAuthority().equals("ROLE_IT") ||
            a.getAuthority().equals("ROLE_SALES") ||
            a.getAuthority().equals("ROLE_WAREHOUSE")
        );
    }
} 