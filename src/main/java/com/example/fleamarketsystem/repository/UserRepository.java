// src/main/java/com/example/fleamarketsystem/repository/UserRepository.java
package com.example.fleamarketsystem.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.fleamarketsystem.entity.User;

public interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByEmailIgnoreCase(String email);

	Optional<User> findByEmail(String email);

	Optional<User> findByName(String name);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

	// キャストは CAST(... AS double precision) にして、:userId との衝突を回避
	@Query(value = """
			SELECT CAST(COALESCE(AVG(r.rating), 0) AS double precision)
			  FROM review r
			 WHERE r.seller_id   = :userId
			    
			""", nativeQuery = true)
	Double averageRatingForUser(@Param("userId") Long userId);
}
