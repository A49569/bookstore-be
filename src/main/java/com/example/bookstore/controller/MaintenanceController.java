package com.example.bookstore.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.example.bookstore.dto.ApiResponse;
import com.example.bookstore.service.MaintenanceService;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/maintenance")
public class MaintenanceController {

    private final MaintenanceService maintenanceService;

    public MaintenanceController(MaintenanceService maintenanceService) {
        this.maintenanceService = maintenanceService;
    }

    /**
     * Public endpoint — bất kỳ ai cũng có thể check trạng thái bảo trì
     */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getMaintenanceStatus() {
        Map<String, Object> status = new HashMap<>();
        status.put("maintenance", maintenanceService.isMaintenanceMode());
        status.put("message", maintenanceService.getMaintenanceMessage());
        status.put("startTime", maintenanceService.getMaintenanceStartTime());
        return ResponseEntity.ok(status);
    }

    /**
     * Bật chế độ bảo trì — chỉ ADMIN hoặc IT
     */
    @PostMapping("/enable")
    @PreAuthorize("hasAnyRole('ADMIN', 'IT')")
    public ResponseEntity<ApiResponse> enableMaintenance(
            @RequestParam(required = false) String message) {
        maintenanceService.setMaintenanceMode(true, message);
        return ResponseEntity.ok(new ApiResponse(true, "Đã bật chế độ bảo trì"));
    }

    /**
     * Tắt chế độ bảo trì — chỉ ADMIN hoặc IT
     */
    @PostMapping("/disable")
    @PreAuthorize("hasAnyRole('ADMIN', 'IT')")
    public ResponseEntity<ApiResponse> disableMaintenance() {
        maintenanceService.setMaintenanceMode(false, null);
        return ResponseEntity.ok(new ApiResponse(true, "Đã tắt chế độ bảo trì"));
    }
}
