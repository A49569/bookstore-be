package com.example.bookstore.service;

import org.springframework.stereotype.Service;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Date;

@Service
public class MaintenanceService {

    private final AtomicBoolean maintenanceMode = new AtomicBoolean(false);
    private final AtomicReference<String> maintenanceMessage = new AtomicReference<>("Hệ thống đang được bảo trì. Vui lòng quay lại sau.");
    private final AtomicReference<Date> maintenanceStartTime = new AtomicReference<>(null);

    public boolean isMaintenanceMode() {
        return maintenanceMode.get();
    }

    public void setMaintenanceMode(boolean enabled, String message) {
        maintenanceMode.set(enabled);
        if (message != null && !message.isBlank()) {
            maintenanceMessage.set(message);
        }
        maintenanceStartTime.set(enabled ? new Date() : null);
    }

    public String getMaintenanceMessage() {
        return maintenanceMessage.get();
    }

    public Date getMaintenanceStartTime() {
        return maintenanceStartTime.get();
    }
}
