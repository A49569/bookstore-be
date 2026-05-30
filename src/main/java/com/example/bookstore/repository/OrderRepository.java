package com.example.bookstore.repository;

import java.util.Date;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.example.bookstore.model.Order;
import com.example.bookstore.model.User;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {
    List<Order> findByUser(User user);
    Page<Order> findByUser(User user, Pageable pageable);
    List<Order> findByStatus(String status);
    Page<Order> findByStatus(String status, Pageable pageable);
    Page<Order> findByUserOrderByOrderDateDesc(User user, Pageable pageable);
    List<Order> findByOrderDateBetween(Date startDate, Date endDate);
    List<Order> findByOrderDateBetweenAndStatus(Date startDate, Date endDate, String status);

    /**
     * Sums totalAmount for all confirmed/paid/shipped/delivered orders for a user.
     *
     * WHY these statuses:
     *  - CONFIRMED = COD order accepted (payment on delivery)
     *  - PAID      = VNPay payment completed
     *  - SHIPPED   = order is on the way (already paid / committed)
     *  - DELIVERED = order received
     *
     * CANCELLED and PENDING are excluded — pending orders haven't been
     * committed to yet; cancelled orders should not count.
     */
    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o " +
           "WHERE o.user = :user " +
           "AND o.status IN ('CONFIRMED', 'PAID', 'SHIPPED', 'DELIVERED', 'EXPORTED')")
    long sumCommittedTotalByUser(@Param("user") User user);
}
