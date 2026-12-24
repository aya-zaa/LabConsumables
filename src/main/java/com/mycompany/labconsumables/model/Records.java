package com.mycompany.labconsumables.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Data records exchanged between the database layer and the interface. */
public final class Records {

    private Records() {
    }

    public record Product(int id, int laboratoryId, String name, String packagingType,
                          BigDecimal contentPerPackage, String unit, int sealedPackages,
                          BigDecimal minThreshold, LocalDate receptionDate, LocalDate expirationDate,
                          boolean archived, List<BigDecimal> openedRemaining) {

        public BigDecimal openedTotal() {
            return openedRemaining.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public BigDecimal totalStock() {
            if (isLoose()) {
                return BigDecimal.valueOf(sealedPackages);
            }
            return contentPerPackage.multiply(BigDecimal.valueOf(sealedPackages)).add(openedTotal());
        }

        public boolean isLoose() {
            return packagingType.contains("بدون") || packagingType.contains("سائب")
                    || packagingType.equalsIgnoreCase("loose");
        }

        public boolean isExpired() {
            return expirationDate != null && expirationDate.isBefore(LocalDate.now());
        }

        public boolean isLow() {
            return totalStock().compareTo(minThreshold) < 0;
        }
    }

    public record Room(int id, int laboratoryId, String name, String laboratoryName,
                       int capacity, int desks, String equipment, boolean archived) {
    }

    public record Laboratory(int id, String name) {
    }

    public record LabSession(int id, String code, int roomId, String roomName, String teacher,
                             String studentGroup, LocalDateTime dateTime, String status) {
    }

    public record Allocation(int id, int sessionId, String sessionCode, int productId,
                             String productName, String unit, Integer openedPackageId,
                             BigDecimal quantityBefore, BigDecimal allocatedQuantity,
                             boolean loose) {
    }

    public record Alert(int productId, String productName, String reasonKey,
                        BigDecimal totalStock, String unit, BigDecimal threshold,
                        LocalDate expirationDate) {
    }

    public record ReportRow(LocalDateTime dateTime, String productName, String sessionCode,
                            String teacher, String studentGroup, String roomName,
                            BigDecimal consumed, String unit) {
    }

    public record DashboardStats(int alerts, int openSessions, int openedPackages,
                                 int totalProducts, int todaySessions, int pendingReturns) {
    }
}
