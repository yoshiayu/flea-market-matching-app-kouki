package com.example.fleamarketsystem.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime; // Add this import

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "app_order")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AppOrder {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne
	@JoinColumn(name = "item_id", nullable = false)
	private Item item;

	@ManyToOne
	@JoinColumn(name = "buyer_id", nullable = false)
	private User buyer;

	@Column(nullable = false, precision = 10, scale = 0)
	private BigDecimal price;

	private String status = "決済待ち"; // default status

	@Column(name = "created_at", nullable = false) // New field
	private LocalDateTime createdAt = LocalDateTime.now();

	@Column(name = "payment_intent_id", unique = true)
	private String paymentIntentId;

    @Column(name = "checkout_session_id", unique = true, length = 128)
    private String checkoutSessionId;

    @Column(name = "checkout_key", nullable = false, unique = true, length = 36)
    private String checkoutKey;

    @Column(name = "destination_account_id", nullable = false, length = 128)
    private String destinationAccountId;

    @Column(name = "application_fee", nullable = false)
    private long applicationFee;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

	public String getPaymentIntentId() {
		return paymentIntentId;
	}

	public void setPaymentIntentId(String paymentIntentId) {
		this.paymentIntentId = paymentIntentId;
	}
}
