package com.example.fleamarketsystem.repository;

import com.example.fleamarketsystem.entity.AppOrder;
import com.example.fleamarketsystem.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface AppOrderRepository extends JpaRepository<AppOrder, Long> {
    List<AppOrder> findByBuyerOrderByIdDesc(User buyer);
    List<AppOrder> findByItem_SellerAndStatusInOrderByIdDesc(User seller, List<String> statuses);
    Optional<AppOrder> findByItemIdAndStatus(Long itemId, String status);
    Optional<AppOrder> findByCheckoutKey(String key);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from AppOrder o where o.id = :id")
    Optional<AppOrder> findByIdForUpdate(@Param("id") Long id);

    @Query("select coalesce(sum(o.price), 0) from AppOrder o where o.paidAt >= :from and o.paidAt < :to")
    BigDecimal sumPaid(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("select o.status, count(o) from AppOrder o where o.createdAt >= :from and o.createdAt < :to group by o.status")
    List<Object[]> countStatuses(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
