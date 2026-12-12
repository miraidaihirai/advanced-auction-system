package com.auction.model;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Đại diện cho một giao dịch đặt giá trong phiên đấu giá.
 */
public class BidTransaction implements Serializable {
    private static final long serialVersionUID = 1L;

    private final String id;
    private final String auctionId;
    private final String bidderId;
    private double amount;
    private LocalDateTime timestamp;

    public BidTransaction(String id, String auctionId, String bidderId, double amount) {
        this.id = id;
        this.auctionId = auctionId;
        this.bidderId = bidderId;
        this.amount = amount;
        this.timestamp = LocalDateTime.now();
    }

    public String getId() {
        return id;
    }

    public String getAuctionId() {
        return auctionId;
    }

    public String getBidderId() {
        return bidderId;
    }

    public double getAmount() {
        return amount;
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(LocalDateTime timestamp) {
        this.timestamp = timestamp;
    }

    @Override
    public String toString() {
        return String.format("BidTransaction[id=%s, auctionId=%s, bidderId=%s, amount=%.2f, time=%s]",
                id, auctionId, bidderId, amount, timestamp);
    }
}
